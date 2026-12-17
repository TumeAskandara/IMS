package com.ims.service;

import com.ims.entity.Company;
import com.ims.exception.AiProviderException;
import com.ims.enums.NotificationPriority;
import com.ims.enums.NotificationType;
import com.ims.repository.CompanyRepository;
import com.ims.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiProactiveAlertService {

    private final CompanyRepository companyRepository;
    private final AiOperationsService aiOperationsService;
    private final NotificationService notificationService;
    private final ShopAssistantService assistantService;

    @Scheduled(cron = "${ims.ai.alerts.cron:0 15 9 * * *}",
            zone = "${ims.ai.weekly-summary.zone:Africa/Douala}")
    public void publishDailyAlerts() {
        for (Company company : companyRepository.findByIsActiveTrueAndIsPlatformFalse()) {
            try {
                TenantContext.runAs(company.getId(), () -> publishForCompany(company.getId()));
            } catch (RuntimeException exception) {
                log.error("Failed to generate AI insights for company {}: {}",
                        company.getId(), exception.getMessage(), exception);
            }
        }
    }

    private void publishForCompany(Long companyId) {
        List<Map<String, Object>> forecast = aiOperationsService.forecastForCurrentTenant();
        List<Map<String, Object>> imminent = forecast.stream()
                .filter(row -> row.get("estimatedDaysUntilStockout") instanceof Long days
                        && days <= ((Number) row.get("assumedLeadDays")).longValue())
                .toList();

        List<Map<String, Object>> anomalies = aiOperationsService.anomaliesForCurrentTenant();
        List<Map<String, Object>> highPriority = anomalies.stream()
                .filter(finding -> "HIGH".equals(finding.get("severity")))
                .toList();
        if (!highPriority.isEmpty() || !imminent.isEmpty()) {
            Map<String, Object> evidence = Map.of("forecastRisks", imminent, "highPriorityFindings", highPriority);
            String message = String.format("%d forecast stock risks and %d high-priority anomaly findings need review.",
                    imminent.size(), highPriority.size());
            if (assistantService.isConfigured()) {
                try {
                    message = assistantService.generateText(
                            "Write a concise operational alert in English. Explain only the supplied evidence; "
                                    + "include product/branch and measured values. Do not claim theft or invent causes. "
                                    + "Tell the owner to verify before acting.",
                            evidence.toString());
                } catch (AiProviderException exception) {
                    log.warn("AI alert explanation unavailable for company {}; using rules-only message: {}",
                            companyId, exception.getMessage());
                }
            }
            notificationService.createNotificationForAllAdminsIfNotRecentlySent(
                    NotificationType.SYSTEM_ALERT,
                    highPriority.isEmpty() ? NotificationPriority.MEDIUM : NotificationPriority.HIGH,
                    "Daily AI operations review",
                    message.length() > 990 ? message.substring(0, 990) : message,
                    LocalDateTime.now().minusHours(23));
        }
        log.info("Generated scheduled AI insights for company {}", companyId);
    }
}
