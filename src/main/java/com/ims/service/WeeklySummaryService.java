package com.ims.service;

import com.ims.dto.analytics.SalesSummaryDTO;
import com.ims.entity.Branch;
import com.ims.entity.Company;
import com.ims.enums.NotificationPriority;
import com.ims.enums.NotificationType;
import com.ims.exception.AiProviderException;
import com.ims.repository.BranchRepository;
import com.ims.repository.CompanyRepository;
import com.ims.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class WeeklySummaryService {

    private final AnalyticsService analyticsService;
    private final DebtService debtService;
    private final InventoryService inventoryService;
    private final BranchRepository branchRepository;
    private final CompanyRepository companyRepository;
    private final NotificationService notificationService;
    private final ShopAssistantService assistantService;

    @Value("${ims.ai.weekly-summary.enabled:true}")
    private boolean scheduledSummariesEnabled;

    @Value("${ims.ai.weekly-summary.language:en}")
    private String summaryLanguage;

    @Value("${ims.ai.weekly-summary.zone:Africa/Douala}")
    private String summaryZone;

    public Map<String, Object> buildSummary(LocalDate start, LocalDate end, Long branchId) {
        if (start == null || end == null || end.isBefore(start)
                || start.isBefore(end.minusDays(30))) {
            throw new IllegalArgumentException("Summary date range must be between 1 and 31 days.");
        }
        LocalDateTime from = start.atStartOfDay();
        LocalDateTime until = end.atTime(23, 59, 59);
        SalesSummaryDTO sales = analyticsService.getSalesSummary(from, until, branchId);
        Map<String, Object> debts = branchId == null
                ? debtService.getDebtSummary() : debtService.getDebtSummaryForBranch(branchId);
        List<Branch> branches = branchId == null
                ? branchRepository.findByIsActiveTrueAndIsDeletedFalse()
                : branchRepository.findById(branchId).map(List::of).orElseGet(List::of);
        int lowStockCount = branches.stream()
                .mapToInt(branch -> inventoryService.getLowStockItems(branch.getId()).size())
                .sum();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("periodStart", start);
        summary.put("periodEnd", end);
        summary.put("branch", branchId == null ? "all accessible branches"
                : branchRepository.findById(branchId).map(Branch::getName).orElse("selected branch"));
        summary.put("salesCount", sales.getTotalSales());
        summary.put("revenue", sales.getTotalRevenue());
        summary.put("netProfit", sales.getTotalProfit());
        summary.put("itemsSold", sales.getTotalItemsSold());
        summary.put("topProducts", analyticsService.getTopProducts(from, until, 5, branchId)
                .stream().map(product -> Map.of(
                        "product", product.getProductName(),
                        "quantitySold", product.getQuantitySold(),
                        "revenue", product.getTotalRevenue()))
                .toList());
        summary.put("lowStockProductCount", lowStockCount);
        summary.put("overdueDebtAmount", debts.getOrDefault("totalOverdue", java.math.BigDecimal.ZERO));
        summary.put("recommendedAction", lowStockCount > 0
                ? "Review low-stock products and replenish where needed."
                : "Review sales and margin trends before placing new orders.");
        return summary;
    }

    @Scheduled(cron = "${ims.ai.weekly-summary.cron:0 0 8 * * MON}",
            zone = "${ims.ai.weekly-summary.zone:Africa/Douala}")
    public void publishWeeklySummaries() {
        if (!scheduledSummariesEnabled) return;
        ZoneId zone = ZoneId.of(summaryZone);
        LocalDate thisWeek = LocalDate.now(zone).with(java.time.DayOfWeek.MONDAY);
        LocalDate previousWeekStart = thisWeek.minusWeeks(1);
        LocalDate previousWeekEnd = thisWeek.minusDays(1);
        List<Company> companies = companyRepository.findByIsActiveTrueAndIsPlatformFalse();
        for (Company company : companies) {
            try {
                TenantContext.runAs(company.getId(), () -> publishForCurrentCompany(
                        company.getId(), previousWeekStart, previousWeekEnd));
            } catch (RuntimeException exception) {
                log.error("Failed to publish weekly summary for company {}: {}",
                        company.getId(), exception.getMessage(), exception);
            }
        }
    }

    private void publishForCurrentCompany(Long companyId, LocalDate start, LocalDate end) {
        Map<String, Object> summary = buildSummary(start, end, null);
        String message = String.format(
                "Weekly summary (%s to %s): %s sales, revenue %s, net profit %s, %s low-stock products, overdue debt %s. %s",
                start, end, summary.get("salesCount"), summary.get("revenue"),
                summary.get("netProfit"), summary.get("lowStockProductCount"),
                summary.get("overdueDebtAmount"), summary.get("recommendedAction"));
        String ownerSummary = message;
        if (assistantService.isConfigured()) {
            try {
                ownerSummary = assistantService.generateText(
                        "Write a concise business owner weekly summary in " + summaryLanguage
                                + ". Use only the supplied figures. Do not invent causes or recommend automatic changes.",
                        message);
            } catch (AiProviderException exception) {
                log.warn("AI narrative unavailable for weekly summary in company {}; sending figures-only summary: {}",
                        companyId, exception.getMessage());
            }
        }
        notificationService.createNotificationForAllAdminsIfNotRecentlySent(
                NotificationType.AI_WEEKLY_SUMMARY,
                NotificationPriority.LOW,
                "Weekly shop summary",
                ownerSummary.length() > 990 ? ownerSummary.substring(0, 990) : ownerSummary,
                LocalDateTime.now().minusDays(6));
        log.info("Published weekly summary for company {}", companyId);
    }
}
