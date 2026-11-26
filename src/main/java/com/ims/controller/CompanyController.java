package com.ims.controller;

import com.ims.dto.request.CompanySettingsRequest;
import com.ims.dto.response.ApiResponse;
import com.ims.dto.response.CompanyResponse;
import com.ims.service.CompanyService;
import com.ims.tenant.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * The signed-in user's own company. Base URL: /api/v1/company
 */
@RestController
@RequestMapping("/api/v1/company")
@RequiredArgsConstructor
@Tag(name = "Company", description = "Own company profile and settings")
@SecurityRequirement(name = "bearerAuth")
public class CompanyController {

    private final CompanyService companyService;

    @GetMapping
    @Operation(summary = "Get my company", description = "Profile, settings, licence limits and current usage")
    public ResponseEntity<ApiResponse<CompanyResponse>> getMyCompany() {
        return ResponseEntity.ok(ApiResponse.success(companyService.getCurrentCompany()));
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update my company settings", description = "Name, contact details, currency, timezone, tax rate, invoice prefix (Admin only)")
    public ResponseEntity<ApiResponse<CompanyResponse>> updateMyCompany(@Valid @RequestBody CompanySettingsRequest request) {
        CompanyResponse company = companyService.updateSettings(TenantContext.require(), request);
        return ResponseEntity.ok(ApiResponse.success("Company settings updated successfully", company));
    }
}
