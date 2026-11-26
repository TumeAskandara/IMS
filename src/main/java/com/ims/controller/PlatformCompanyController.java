package com.ims.controller;

import com.ims.dto.request.CompanyCreateRequest;
import com.ims.dto.request.CompanyLimitsRequest;
import com.ims.dto.request.CompanySettingsRequest;
import com.ims.dto.request.ResetPasswordRequest;
import com.ims.dto.response.ApiResponse;
import com.ims.dto.response.CompanyResponse;
import com.ims.service.CompanyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Platform owner (SUPER_ADMIN) endpoints for onboarding and managing the companies that use
 * the system. Base URL: /api/v1/platform/companies
 */
@RestController
@RequestMapping("/api/v1/platform/companies")
@RequiredArgsConstructor
@Tag(name = "Platform - Companies", description = "Onboard and manage companies (SUPER_ADMIN only)")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformCompanyController {

    private final CompanyService companyService;

    @PostMapping
    @Operation(summary = "Create company",
            description = "Registers a company, creates its 'HQ' branch and its first ADMIN user")
    public ResponseEntity<ApiResponse<CompanyResponse>> createCompany(@Valid @RequestBody CompanyCreateRequest request) {
        CompanyResponse company = companyService.createCompany(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Company created successfully", company));
    }

    @GetMapping
    @Operation(summary = "List companies")
    public ResponseEntity<ApiResponse<Page<CompanyResponse>>> listCompanies(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        Page<CompanyResponse> companies = companyService.listCompanies(PageRequest.of(page, size, Sort.by("id")));
        return ResponseEntity.ok(ApiResponse.success(companies));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get company", description = "Includes current branch and user counts")
    public ResponseEntity<ApiResponse<CompanyResponse>> getCompany(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(companyService.getCompanyWithUsage(id)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update company profile and settings")
    public ResponseEntity<ApiResponse<CompanyResponse>> updateCompany(
            @PathVariable Long id,
            @Valid @RequestBody CompanySettingsRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success("Company updated successfully",
                companyService.updateSettings(id, request)));
    }

    @PutMapping("/{id}/limits")
    @Operation(summary = "Set licence limits", description = "Maximum branches / users; null = unlimited")
    public ResponseEntity<ApiResponse<CompanyResponse>> updateLimits(
            @PathVariable Long id,
            @Valid @RequestBody CompanyLimitsRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success("Limits updated successfully",
                companyService.updateLimits(id, request)));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Enable or disable a company",
            description = "A disabled company's users can no longer log in and their tokens stop working")
    public ResponseEntity<ApiResponse<CompanyResponse>> setStatus(
            @PathVariable Long id,
            @RequestParam boolean active
    ) {
        return ResponseEntity.ok(ApiResponse.success(active ? "Company enabled" : "Company disabled",
                companyService.setActive(id, active)));
    }

    @PostMapping("/{id}/reset-password")
    @Operation(summary = "Reset a company user's password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @PathVariable Long id,
            @Valid @RequestBody ResetPasswordRequest request
    ) {
        companyService.resetUserPassword(id, request.getUsername(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.success("Password reset successfully", null));
    }
}
