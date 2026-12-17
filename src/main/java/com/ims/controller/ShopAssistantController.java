package com.ims.controller;

import com.ims.dto.request.AssistantQuestionRequest;
import com.ims.dto.response.ApiResponse;
import com.ims.dto.response.AssistantAnswer;
import com.ims.service.ShopAssistantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assistant")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Shop Assistant", description = "Read-only AI answers grounded in company data")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class ShopAssistantController {

    private final ShopAssistantService shopAssistantService;

    @PostMapping("/ask")
    @Operation(summary = "Ask the shop assistant", description = "Answers in English or French using read-only company data")
    public ResponseEntity<ApiResponse<AssistantAnswer>> ask(
            @Valid @RequestBody AssistantQuestionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(shopAssistantService.ask(request.getQuestion())));
    }
}
