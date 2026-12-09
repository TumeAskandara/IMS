package com.ims.controller;

import com.ims.dto.request.TransferRequest;
import com.ims.dto.response.ApiResponse;
import com.ims.dto.response.StockTransferDTO;
import com.ims.service.TransferService;
import com.ims.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/transfers")
@RequiredArgsConstructor
@Tag(name = "Transfer Management", description = "Inter-branch stock transfer operations")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class TransferController {

    private final TransferService transferService;
    private final SecurityUtils securityUtils;

    @PostMapping
    @Operation(summary = "Create transfer", description = "Create new transfer request. Set directTransfer=true to immediately update stock at both branches.")
    public ResponseEntity<ApiResponse<StockTransferDTO>> createTransfer(
            @Valid @RequestBody TransferRequest request
    ) {
        securityUtils.validateTransferAccess(request.getSourceBranchId(), request.getDestinationBranchId());

        StockTransferDTO transfer;
        String message;
        if (Boolean.TRUE.equals(request.getDirectTransfer())) {
            transfer = transferService.directTransfer(request);
            message = "Transfer completed successfully — stock updated";
        } else {
            transfer = transferService.createTransfer(request);
            message = "Transfer created successfully";
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(message, transfer));
    }

    @GetMapping
    @Operation(summary = "Get all transfers", description = "List all transfers with filters")
    public ResponseEntity<ApiResponse<Page<StockTransferDTO>>> getAllTransfers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, size);
        Long branchId = securityUtils.resolveBranchId(null);
        Page<StockTransferDTO> transfers;
        if (branchId != null) {
            transfers = transferService.getTransfersByBranch(branchId, pageable);
        } else {
            transfers = transferService.getAllTransfers(pageable);
        }
        return ResponseEntity.ok(ApiResponse.success(transfers));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get transfer details")
    public ResponseEntity<ApiResponse<StockTransferDTO>> getTransferById(@PathVariable Long id) {
        StockTransferDTO transfer = transferService.getTransferById(id);
        securityUtils.validateTransferAccess(transfer.getSourceBranchId(), transfer.getDestinationBranchId());
        return ResponseEntity.ok(ApiResponse.success(transfer));
    }

    @PatchMapping("/{id}/approve")
    @Operation(summary = "Approve transfer")
    public ResponseEntity<ApiResponse<StockTransferDTO>> approveTransfer(@PathVariable Long id) {
        StockTransferDTO existing = transferService.getTransferById(id);
        securityUtils.validateTransferAccess(existing.getSourceBranchId(), existing.getDestinationBranchId());
        StockTransferDTO transfer = transferService.approveTransfer(id);
        return ResponseEntity.ok(ApiResponse.success("Transfer approved", transfer));
    }

    @PatchMapping("/{id}/ship")
    @Operation(summary = "Mark as shipped")
    public ResponseEntity<ApiResponse<StockTransferDTO>> shipTransfer(@PathVariable Long id) {
        StockTransferDTO existing = transferService.getTransferById(id);
        securityUtils.validateBranchAccess(existing.getSourceBranchId());
        StockTransferDTO transfer = transferService.shipTransfer(id);
        return ResponseEntity.ok(ApiResponse.success("Transfer shipped", transfer));
    }

    @PatchMapping("/{id}/receive")
    @Operation(summary = "Confirm receipt", description = "Confirm receipt. Optionally provide per-item received quantities; defaults to shipped quantities.")
    public ResponseEntity<ApiResponse<StockTransferDTO>> receiveTransfer(
            @PathVariable Long id,
            @RequestBody(required = false) List<Integer> receivedQuantities
    ) {
        StockTransferDTO existing = transferService.getTransferById(id);
        securityUtils.validateBranchAccess(existing.getDestinationBranchId());
        StockTransferDTO transfer = transferService.receiveTransfer(id, receivedQuantities);
        return ResponseEntity.ok(ApiResponse.success("Transfer received", transfer));
    }

    @PatchMapping("/{id}/reject")
    @Operation(summary = "Reject transfer")
    public ResponseEntity<ApiResponse<StockTransferDTO>> rejectTransfer(
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "") String reason
    ) {
        StockTransferDTO existing = transferService.getTransferById(id);
        securityUtils.validateTransferAccess(existing.getSourceBranchId(), existing.getDestinationBranchId());
        StockTransferDTO transfer = transferService.rejectTransfer(id, reason);
        return ResponseEntity.ok(ApiResponse.success("Transfer rejected", transfer));
    }
}
