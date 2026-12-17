package com.ims.controller;

import com.ims.dto.response.ApiResponse;
import com.ims.service.AiOperationsService;
import com.ims.service.WeeklySummaryService;
import com.ims.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "AI Business Insights", description = "Read-only forecasts, anomalies, and human-reviewed drafts")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class AiOperationsController {

    private final AiOperationsService aiOperationsService;
    private final WeeklySummaryService weeklySummaryService;
    private final SecurityUtils securityUtils;

    @GetMapping("/forecast")
    @Operation(summary = "Forecast stock risk and suggested reorder quantities")
    public ResponseEntity<ApiResponse<?>> forecast(@RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(aiOperationsService.forecast(
                securityUtils.resolveBranchId(branchId))));
    }

    @PostMapping("/forecast/explanation")
    @Operation(summary = "Explain forecast results in English or French")
    public ResponseEntity<ApiResponse<Map<String, Object>>> explainForecast(
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "en") String language) {
        Long effectiveBranch = securityUtils.resolveBranchId(branchId);
        var forecasts = aiOperationsService.forecast(effectiveBranch);
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "forecasts", forecasts,
                "explanation", aiOperationsService.explain(language, "stock forecast", forecasts))));
    }

    @GetMapping("/anomalies")
    @Operation(summary = "Find stock losses, below-cost sales, discounts, and delayed transfers")
    public ResponseEntity<ApiResponse<?>> anomalies(@RequestParam(required = false) Long branchId) {
        Long effectiveBranch = securityUtils.resolveBranchId(branchId);
        LocalDateTime periodEnd = LocalDateTime.now();
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "periodStart", periodEnd.minusDays(30),
                "periodEnd", periodEnd,
                "findings", aiOperationsService.anomalies(effectiveBranch))));
    }

    @PostMapping("/anomalies/explanation")
    @Operation(summary = "Explain rule-based anomaly findings in English or French")
    public ResponseEntity<ApiResponse<Map<String, Object>>> explainAnomalies(
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "en") String language) {
        Long effectiveBranch = securityUtils.resolveBranchId(branchId);
        var findings = aiOperationsService.anomalies(effectiveBranch);
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "periodStart", LocalDateTime.now().minusDays(30),
                "periodEnd", LocalDateTime.now(),
                "findings", findings,
                "explanation", aiOperationsService.explain(language, "anomaly", findings))));
    }

    @GetMapping("/pricing-advice")
    @Operation(summary = "Suggest prices that meet the configured target margin")
    public ResponseEntity<ApiResponse<?>> pricingAdvice(@RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(aiOperationsService.pricingAdvice(
                securityUtils.resolveBranchId(branchId))));
    }

    @PostMapping("/pricing-advice/explanation")
    @Operation(summary = "Explain pricing advice in English or French")
    public ResponseEntity<ApiResponse<Map<String, Object>>> explainPricingAdvice(
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "en") String language) {
        Long effectiveBranch = securityUtils.resolveBranchId(branchId);
        var advice = aiOperationsService.pricingAdvice(effectiveBranch);
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "advice", advice,
                "explanation", aiOperationsService.explain(language, "pricing advice", advice))));
    }

    @PostMapping(value = "/documents/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Extract an invoice or delivery note into a review-only purchase draft")
    public ResponseEntity<ApiResponse<Map<String, Object>>> extractDocument(
            @RequestParam Long branchId,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success(aiOperationsService.extractDocument(
                securityUtils.resolveBranchId(branchId), file)));
    }

    @PostMapping("/debts/{debtId}/reminder-draft")
    @Operation(summary = "Draft a polite payment reminder without sending it")
    public ResponseEntity<ApiResponse<Map<String, Object>>> debtReminderDraft(
            @PathVariable Long debtId,
            @RequestParam(defaultValue = "en") String language) {
        return ResponseEntity.ok(ApiResponse.success(
                aiOperationsService.debtReminderDraft(debtId, language)));
    }

    @GetMapping("/debts/risk")
    @Operation(summary = "Rank outstanding debts by rule-based collection priority")
    public ResponseEntity<ApiResponse<?>> debtorRisk(@RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(aiOperationsService.debtorRisk(
                securityUtils.resolveBranchId(branchId))));
    }

    @GetMapping("/weekly-summary")
    @Operation(summary = "Get a summary of the last seven days")
    public ResponseEntity<ApiResponse<Map<String, Object>>> weeklySummary(
            @RequestParam(required = false) Long branchId) {
        Long effectiveBranch = securityUtils.resolveBranchId(branchId);
        LocalDate end = LocalDate.now();
        return ResponseEntity.ok(ApiResponse.success(weeklySummaryService.buildSummary(
                end.minusDays(6), end, effectiveBranch)));
    }
}
