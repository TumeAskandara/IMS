package com.ims.service;

import com.ims.dto.request.TransferItemRequest;
import com.ims.dto.request.TransferRequest;
import com.ims.dto.response.StockTransferDTO;
import com.ims.entity.*;
import com.ims.enums.Role;
import com.ims.enums.TransferStatus;
import com.ims.exception.BadRequestException;
import com.ims.exception.ResourceNotFoundException;
import com.ims.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock private StockTransferRepository stockTransferRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private ProductRepository productRepository;
    @Mock private UserRepository userRepository;
    @Mock private BranchInventoryRepository branchInventoryRepository;
    @Mock private StockMovementRepository stockMovementRepository;
    @Mock private NotificationService notificationService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private TransferService transferService;

    private Branch sourceBranch;
    private Branch destBranch;
    private User user;
    private Product product;
    private BranchInventory sourceInventory;
    private StockTransfer transfer;
    private TransferRequest transferRequest;

    @BeforeEach
    void setUp() {
        sourceBranch = Branch.builder().id(1L).code("BR01").name("Source Branch").build();
        destBranch = Branch.builder().id(2L).code("BR02").name("Dest Branch").build();
        user = User.builder().id(1L).username("admin1").fullName("Admin User").build();
        product = Product.builder().id(1L).sku("BRK-001").name("Brake Pads").build();

        sourceInventory = BranchInventory.builder()
                .id(1L).branch(sourceBranch).product(product)
                .quantityOnHand(50).quantityReserved(0).quantityAvailable(50)
                .build();

        TransferItem transferItem = TransferItem.builder()
                .id(1L).product(product)
                .quantityRequested(10)
                .build();

        transfer = StockTransfer.builder()
                .id(1L)
                .transferNumber("TRF-BR01-BR02-123")
                .sourceBranch(sourceBranch)
                .destinationBranch(destBranch)
                .requestedBy(user)
                .requestDate(LocalDateTime.now())
                .status(TransferStatus.PENDING)
                .transferItems(new ArrayList<>(List.of(transferItem)))
                .build();
        transferItem.setStockTransfer(transfer);

        TransferItemRequest itemReq = new TransferItemRequest();
        itemReq.setProductId(1L);
        itemReq.setQuantityRequested(10);

        transferRequest = new TransferRequest();
        transferRequest.setSourceBranchId(1L);
        transferRequest.setDestinationBranchId(2L);
        transferRequest.setItems(List.of(itemReq));
        transferRequest.setNotes("Test transfer");
    }

    private void mockSecurityContext() {
        Authentication auth = mock(Authentication.class);
        SecurityContext secCtx = mock(SecurityContext.class);
        when(secCtx.getAuthentication()).thenReturn(auth);
        when(auth.getName()).thenReturn("admin1");
        SecurityContextHolder.setContext(secCtx);
    }

    @Nested
    @DisplayName("Create Transfer")
    class CreateTransfer {

        @Test
        @DisplayName("Should create transfer successfully")
        void shouldCreateTransferSuccessfully() {
            mockSecurityContext();

            when(branchRepository.findById(1L)).thenReturn(Optional.of(sourceBranch));
            when(branchRepository.findById(2L)).thenReturn(Optional.of(destBranch));
            when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(stockTransferRepository.save(any(StockTransfer.class))).thenReturn(transfer);

            StockTransferDTO result = transferService.createTransfer(transferRequest);

            assertThat(result).isNotNull();
            assertThat(result.getSourceBranchId()).isEqualTo(1L);
            assertThat(result.getDestinationBranchId()).isEqualTo(2L);
            assertThat(result.getStatus()).isEqualTo(TransferStatus.PENDING);

            verify(auditLogService).logCreate(eq("StockTransfer"), eq(1L), anyMap());
        }

        @Test
        @DisplayName("Should reject same source and destination")
        void shouldRejectSameSourceAndDest() {
            Authentication auth = mock(Authentication.class);
            SecurityContext secCtx = mock(SecurityContext.class);
            lenient().when(secCtx.getAuthentication()).thenReturn(auth);
            lenient().when(auth.getName()).thenReturn("admin1");
            SecurityContextHolder.setContext(secCtx);
            transferRequest.setDestinationBranchId(1L);

            when(branchRepository.findById(1L)).thenReturn(Optional.of(sourceBranch));

            assertThatThrownBy(() -> transferService.createTransfer(transferRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("cannot be the same");
        }
    }

    @Nested
    @DisplayName("Approve Transfer")
    class ApproveTransfer {

        @Test
        @DisplayName("Should approve transfer successfully")
        void shouldApproveTransferSuccessfully() {
            mockSecurityContext();

            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));
            when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(sourceInventory));
            when(branchInventoryRepository.save(any())).thenReturn(sourceInventory);
            when(stockTransferRepository.save(any(StockTransfer.class))).thenReturn(transfer);
            when(userRepository.findByBranchAndRole(destBranch, Role.MANAGER)).thenReturn(List.of());

            StockTransferDTO result = transferService.approveTransfer(1L);

            assertThat(result).isNotNull();
            verify(auditLogService).logAction(eq("StockTransfer"), eq(1L), eq("APPROVED"), anyString());
        }

        @Test
        @DisplayName("Should reject approving non-pending transfer")
        void shouldRejectApprovingNonPending() {
            transfer.setStatus(TransferStatus.SHIPPED);
            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));

            assertThatThrownBy(() -> transferService.approveTransfer(1L))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("not in pending status");
        }

        @Test
        @DisplayName("Should reject when insufficient stock for approval")
        void shouldRejectWhenInsufficientStock() {
            mockSecurityContext();
            sourceInventory.setQuantityAvailable(5); // Only 5, need 10

            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));
            when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(sourceInventory));

            assertThatThrownBy(() -> transferService.approveTransfer(1L))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Insufficient stock");
        }
    }

    @Nested
    @DisplayName("Ship Transfer")
    class ShipTransfer {

        @Test
        @DisplayName("Should ship transfer successfully")
        void shouldShipTransferSuccessfully() {
            transfer.setStatus(TransferStatus.APPROVED);

            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(sourceInventory));
            when(branchInventoryRepository.save(any())).thenReturn(sourceInventory);
            when(stockTransferRepository.save(any(StockTransfer.class))).thenReturn(transfer);

            StockTransferDTO result = transferService.shipTransfer(1L);

            assertThat(result).isNotNull();
            verify(stockMovementRepository).save(any(StockMovement.class));
            verify(auditLogService).logAction(eq("StockTransfer"), eq(1L), eq("SHIPPED"), anyString());
        }

        @Test
        @DisplayName("Should reject shipping non-approved transfer")
        void shouldRejectShippingNonApproved() {
            // transfer is still PENDING
            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));

            assertThatThrownBy(() -> transferService.shipTransfer(1L))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("must be approved");
        }
    }

    @Nested
    @DisplayName("Receive Transfer")
    class ReceiveTransfer {

        @Test
        @DisplayName("Should receive transfer successfully")
        void shouldReceiveTransferSuccessfully() {
            transfer.setStatus(TransferStatus.SHIPPED);
            transfer.getTransferItems().get(0).setQuantityShipped(10);

            BranchInventory destInventory = BranchInventory.builder()
                    .id(2L).branch(destBranch).product(product)
                    .quantityOnHand(20).quantityReserved(0).quantityAvailable(20)
                    .build();

            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(2L, 1L))
                    .thenReturn(Optional.of(destInventory));
            when(branchInventoryRepository.save(any())).thenReturn(destInventory);
            when(stockTransferRepository.save(any(StockTransfer.class))).thenReturn(transfer);

            StockTransferDTO result = transferService.receiveTransfer(1L, List.of(10));

            assertThat(result).isNotNull();
            verify(stockMovementRepository).save(any(StockMovement.class));
            verify(auditLogService).logAction(eq("StockTransfer"), eq(1L), eq("RECEIVED"), anyString());
        }

        @Test
        @DisplayName("Should reject receiving non-shipped transfer")
        void shouldRejectReceivingNonShipped() {
            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));

            assertThatThrownBy(() -> transferService.receiveTransfer(1L, List.of(10)))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("must be shipped");
        }

        @Test
        @DisplayName("Should reject mismatched quantities count")
        void shouldRejectMismatchedQuantitiesCount() {
            transfer.setStatus(TransferStatus.SHIPPED);
            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));

            assertThatThrownBy(() -> transferService.receiveTransfer(1L, List.of(10, 5)))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("count mismatch");
        }
    }

    @Nested
    @DisplayName("Reject Transfer")
    class RejectTransfer {

        @Test
        @DisplayName("Should reject transfer successfully")
        void shouldRejectTransferSuccessfully() {
            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));
            when(stockTransferRepository.save(any(StockTransfer.class))).thenReturn(transfer);

            StockTransferDTO result = transferService.rejectTransfer(1L, "Not needed");

            assertThat(result).isNotNull();
            verify(notificationService).createNotification(anyLong(), any(), any(), anyString(), anyString());
            verify(auditLogService).logAction(eq("StockTransfer"), eq(1L), eq("REJECTED"), anyString());
        }

        @Test
        @DisplayName("Should reject non-pending transfer rejection")
        void shouldRejectNonPendingRejection() {
            transfer.setStatus(TransferStatus.APPROVED);
            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));

            assertThatThrownBy(() -> transferService.rejectTransfer(1L, "Reason"))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Only pending");
        }
    }

    @Nested
    @DisplayName("Query Transfers")
    class QueryTransfers {

        @Test
        @DisplayName("Should get transfer by ID")
        void shouldGetTransferById() {
            when(stockTransferRepository.findById(1L)).thenReturn(Optional.of(transfer));

            StockTransferDTO result = transferService.getTransferById(1L);

            assertThat(result).isNotNull();
            assertThat(result.getTransferNumber()).isEqualTo("TRF-BR01-BR02-123");
        }

        @Test
        @DisplayName("Should throw when transfer not found")
        void shouldThrowWhenNotFound() {
            when(stockTransferRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> transferService.getTransferById(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }
}
