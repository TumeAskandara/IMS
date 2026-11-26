package com.ims.service;

import com.ims.dto.purchaseorder.*;
import com.ims.entity.*;
import com.ims.enums.PurchaseOrderStatus;
import com.ims.exception.ResourceNotFoundException;
import com.ims.repository.*;
import com.ims.util.SecurityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PurchaseOrderServiceTest {

    @Mock private PurchaseOrderRepository purchaseOrderRepository;
    @Mock private PurchaseOrderItemRepository purchaseOrderItemRepository;
    @Mock private SupplierRepository supplierRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private ProductRepository productRepository;
    @Mock private BranchInventoryRepository branchInventoryRepository;
    @Mock private StockMovementRepository stockMovementRepository;
    @Mock private NotificationService notificationService;
    @Mock private SecurityUtils securityUtils;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private PurchaseOrderService purchaseOrderService;

    private Supplier supplier;
    private Branch branch;
    private User user;
    private Product product;
    private PurchaseOrder purchaseOrder;
    private PurchaseOrderRequest poRequest;

    @BeforeEach
    void setUp() {
        supplier = Supplier.builder()
                .id(1L).name("Auto Parts Co").contactPerson("Contact")
                .phone("123").email("supplier@test.com")
                .build();

        branch = Branch.builder().id(1L).code("BR01").name("Main Branch").build();
        user = User.builder().id(1L).username("admin1").fullName("Admin User").build();
        product = Product.builder().id(1L).sku("BRK-001").name("Brake Pads")
                .unitPrice(new BigDecimal("89.99")).costPrice(new BigDecimal("45.00")).build();

        PurchaseOrderItem poItem = PurchaseOrderItem.builder()
                .id(1L).product(product)
                .quantityOrdered(20).quantityReceived(0).quantityDamaged(0)
                .unitCost(new BigDecimal("45.00"))
                .lineTotal(new BigDecimal("900.00"))
                .build();

        purchaseOrder = PurchaseOrder.builder()
                .id(1L).poNumber("PO-000001")
                .supplier(supplier).branch(branch).orderedBy(user)
                .orderDate(LocalDateTime.now())
                .status(PurchaseOrderStatus.DRAFT)
                .subtotal(new BigDecimal("900.00"))
                .taxAmount(BigDecimal.ZERO)
                .shippingCost(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("900.00"))
                .items(new ArrayList<>(List.of(poItem)))
                .build();
        poItem.setPurchaseOrder(purchaseOrder);

        PurchaseOrderItemRequest itemReq = new PurchaseOrderItemRequest();
        itemReq.setProductId(1L);
        itemReq.setQuantityOrdered(20);
        itemReq.setUnitCost(new BigDecimal("45.00"));

        poRequest = new PurchaseOrderRequest();
        poRequest.setSupplierId(1L);
        poRequest.setBranchId(1L);
        poRequest.setExpectedDeliveryDate(LocalDate.now().plusDays(14));
        poRequest.setTaxAmount(BigDecimal.ZERO);
        poRequest.setShippingCost(BigDecimal.ZERO);
        poRequest.setItems(List.of(itemReq));
    }

    @Nested
    @DisplayName("Create Purchase Order")
    class CreatePO {

        @Test
        @DisplayName("Should create PO successfully")
        void shouldCreatePOSuccessfully() {
            when(supplierRepository.findById(1L)).thenReturn(Optional.of(supplier));
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(securityUtils.getCurrentUser()).thenReturn(user);
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(purchaseOrderRepository.count()).thenReturn(0L);
            when(purchaseOrderRepository.save(any(PurchaseOrder.class))).thenReturn(purchaseOrder);

            PurchaseOrderDTO result = purchaseOrderService.createPurchaseOrder(poRequest);

            assertThat(result).isNotNull();
            assertThat(result.getPoNumber()).isEqualTo("PO-000001");
            assertThat(result.getStatus()).isEqualTo("DRAFT");
            assertThat(result.getTotalAmount()).isEqualByComparingTo(new BigDecimal("900.00"));

            verify(auditLogService).logCreate(eq("PurchaseOrder"), eq(1L), anyMap());
        }

        @Test
        @DisplayName("Should throw when supplier not found")
        void shouldThrowWhenSupplierNotFound() {
            when(supplierRepository.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> purchaseOrderService.createPurchaseOrder(poRequest))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Should throw when branch not found")
        void shouldThrowWhenBranchNotFound() {
            when(supplierRepository.findById(1L)).thenReturn(Optional.of(supplier));
            when(branchRepository.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> purchaseOrderService.createPurchaseOrder(poRequest))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Submit Purchase Order")
    class SubmitPO {

        @Test
        @DisplayName("Should submit PO successfully")
        void shouldSubmitPOSuccessfully() {
            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));
            when(purchaseOrderRepository.save(any(PurchaseOrder.class))).thenReturn(purchaseOrder);

            PurchaseOrderDTO result = purchaseOrderService.submitPurchaseOrder(1L);

            assertThat(result).isNotNull();
            assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.SUBMITTED);
            verify(notificationService).createNotificationForAllAdmins(any(), any(), anyString(), anyString());
            verify(auditLogService).logAction(eq("PurchaseOrder"), eq(1L), eq("SUBMITTED"), anyString());
        }

        @Test
        @DisplayName("Should reject submitting non-draft PO")
        void shouldRejectSubmittingNonDraft() {
            purchaseOrder.setStatus(PurchaseOrderStatus.SUBMITTED);
            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));

            assertThatThrownBy(() -> purchaseOrderService.submitPurchaseOrder(1L))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Cannot submit");
        }
    }

    @Nested
    @DisplayName("Approve Purchase Order")
    class ApprovePO {

        @Test
        @DisplayName("Should approve PO successfully")
        void shouldApprovePOSuccessfully() {
            purchaseOrder.setStatus(PurchaseOrderStatus.SUBMITTED);
            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));
            when(securityUtils.getCurrentUser()).thenReturn(user);
            when(purchaseOrderRepository.save(any(PurchaseOrder.class))).thenReturn(purchaseOrder);

            PurchaseOrderDTO result = purchaseOrderService.approvePurchaseOrder(1L);

            assertThat(result).isNotNull();
            assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.APPROVED);
            assertThat(purchaseOrder.getApprovedBy()).isEqualTo(user);
            verify(auditLogService).logAction(eq("PurchaseOrder"), eq(1L), eq("APPROVED"), anyString());
        }

        @Test
        @DisplayName("Should reject approving non-submitted PO")
        void shouldRejectApprovingNonSubmitted() {
            // PO is still DRAFT
            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));

            assertThatThrownBy(() -> purchaseOrderService.approvePurchaseOrder(1L))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Cannot approve");
        }
    }

    @Nested
    @DisplayName("Receive Goods")
    class ReceiveGoods {

        @Test
        @DisplayName("Should receive goods successfully")
        void shouldReceiveGoodsSuccessfully() {
            purchaseOrder.setStatus(PurchaseOrderStatus.APPROVED);

            GoodsReceiptItemRequest receiptItem = new GoodsReceiptItemRequest();
            receiptItem.setPoItemId(1L);
            receiptItem.setQuantityReceived(20);
            receiptItem.setQuantityDamaged(0);

            GoodsReceiptRequest receiptRequest = new GoodsReceiptRequest();
            receiptRequest.setItems(List.of(receiptItem));

            BranchInventory inv = BranchInventory.builder()
                    .id(1L).branch(branch).product(product)
                    .quantityOnHand(30).quantityReserved(0).quantityAvailable(30)
                    .build();

            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(inv));
            when(branchInventoryRepository.save(any())).thenReturn(inv);
            when(purchaseOrderRepository.save(any(PurchaseOrder.class))).thenReturn(purchaseOrder);

            PurchaseOrderDTO result = purchaseOrderService.receiveGoods(1L, receiptRequest);

            assertThat(result).isNotNull();
            assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.RECEIVED);
            verify(stockMovementRepository).save(any(StockMovement.class));
            verify(auditLogService).logAction(eq("PurchaseOrder"), eq(1L), eq("GOODS_RECEIVED"), anyString());
        }

        @Test
        @DisplayName("Should partially receive goods")
        void shouldPartiallyReceiveGoods() {
            purchaseOrder.setStatus(PurchaseOrderStatus.APPROVED);

            GoodsReceiptItemRequest receiptItem = new GoodsReceiptItemRequest();
            receiptItem.setPoItemId(1L);
            receiptItem.setQuantityReceived(10); // Only 10 of 20
            receiptItem.setQuantityDamaged(0);

            GoodsReceiptRequest receiptRequest = new GoodsReceiptRequest();
            receiptRequest.setItems(List.of(receiptItem));

            BranchInventory inv = BranchInventory.builder()
                    .id(1L).branch(branch).product(product)
                    .quantityOnHand(30).quantityReserved(0).quantityAvailable(30)
                    .build();

            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(inv));
            when(branchInventoryRepository.save(any())).thenReturn(inv);
            when(purchaseOrderRepository.save(any(PurchaseOrder.class))).thenReturn(purchaseOrder);

            purchaseOrderService.receiveGoods(1L, receiptRequest);

            assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.PARTIALLY_RECEIVED);
        }

        @Test
        @DisplayName("Should reject receiving for draft PO")
        void shouldRejectReceivingForDraftPO() {
            // PO is still DRAFT
            GoodsReceiptRequest receiptRequest = new GoodsReceiptRequest();
            receiptRequest.setItems(List.of());

            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));

            assertThatThrownBy(() -> purchaseOrderService.receiveGoods(1L, receiptRequest))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Cannot receive goods");
        }

        @Test
        @DisplayName("Should reject receiving more than ordered")
        void shouldRejectReceivingMoreThanOrdered() {
            purchaseOrder.setStatus(PurchaseOrderStatus.APPROVED);

            GoodsReceiptItemRequest receiptItem = new GoodsReceiptItemRequest();
            receiptItem.setPoItemId(1L);
            receiptItem.setQuantityReceived(25); // More than 20 ordered
            receiptItem.setQuantityDamaged(0);

            GoodsReceiptRequest receiptRequest = new GoodsReceiptRequest();
            receiptRequest.setItems(List.of(receiptItem));

            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));

            assertThatThrownBy(() -> purchaseOrderService.receiveGoods(1L, receiptRequest))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("exceeds ordered");
        }
    }

    @Nested
    @DisplayName("Cancel Purchase Order")
    class CancelPO {

        @Test
        @DisplayName("Should cancel PO successfully")
        void shouldCancelPOSuccessfully() {
            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));
            when(purchaseOrderRepository.save(any(PurchaseOrder.class))).thenReturn(purchaseOrder);

            PurchaseOrderDTO result = purchaseOrderService.cancelPurchaseOrder(1L, "No longer needed");

            assertThat(result).isNotNull();
            assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.CANCELLED);
            assertThat(purchaseOrder.getCancellationReason()).isEqualTo("No longer needed");
            verify(auditLogService).logAction(eq("PurchaseOrder"), eq(1L), eq("CANCELLED"), anyString());
        }

        @Test
        @DisplayName("Should reject cancelling received PO")
        void shouldRejectCancellingReceivedPO() {
            purchaseOrder.setStatus(PurchaseOrderStatus.RECEIVED);
            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));

            assertThatThrownBy(() -> purchaseOrderService.cancelPurchaseOrder(1L, "Reason"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Cannot cancel");
        }
    }

    @Nested
    @DisplayName("Query Purchase Orders")
    class QueryPO {

        @Test
        @DisplayName("Should get PO by ID")
        void shouldGetPOById() {
            when(purchaseOrderRepository.findByIdWithItems(1L)).thenReturn(Optional.of(purchaseOrder));

            PurchaseOrderDTO result = purchaseOrderService.getPurchaseOrderById(1L);

            assertThat(result).isNotNull();
            assertThat(result.getPoNumber()).isEqualTo("PO-000001");
        }

        @Test
        @DisplayName("Should throw when PO not found")
        void shouldThrowWhenPONotFound() {
            when(purchaseOrderRepository.findByIdWithItems(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> purchaseOrderService.getPurchaseOrderById(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }
}
