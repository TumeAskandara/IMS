package com.ims.entity;

import com.ims.enums.PurchaseOrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.*;

class PurchaseOrderEntityTest {

    private PurchaseOrder purchaseOrder;

    @BeforeEach
    void setUp() {
        purchaseOrder = PurchaseOrder.builder()
                .id(1L)
                .poNumber("PO-000001")
                .orderDate(LocalDateTime.now())
                .status(PurchaseOrderStatus.DRAFT)
                .subtotal(BigDecimal.ZERO)
                .taxAmount(new BigDecimal("50.00"))
                .shippingCost(new BigDecimal("25.00"))
                .totalAmount(BigDecimal.ZERO)
                .items(new ArrayList<>())
                .build();
    }

    @Test
    @DisplayName("Should add item to PO")
    void shouldAddItem() {
        Product product = Product.builder().id(1L).name("Brake Pads").build();
        PurchaseOrderItem item = PurchaseOrderItem.builder()
                .product(product)
                .quantityOrdered(10)
                .unitCost(new BigDecimal("45.00"))
                .lineTotal(new BigDecimal("450.00"))
                .build();

        purchaseOrder.addItem(item);

        assertThat(purchaseOrder.getItems()).hasSize(1);
        assertThat(item.getPurchaseOrder()).isEqualTo(purchaseOrder);
    }

    @Test
    @DisplayName("Should remove item from PO")
    void shouldRemoveItem() {
        Product product = Product.builder().id(1L).name("Brake Pads").build();
        PurchaseOrderItem item = PurchaseOrderItem.builder()
                .product(product)
                .quantityOrdered(10)
                .unitCost(new BigDecimal("45.00"))
                .lineTotal(new BigDecimal("450.00"))
                .build();

        purchaseOrder.addItem(item);
        purchaseOrder.removeItem(item);

        assertThat(purchaseOrder.getItems()).isEmpty();
        assertThat(item.getPurchaseOrder()).isNull();
    }

    @Test
    @DisplayName("Should recalculate totals correctly")
    void shouldRecalculateTotals() {
        Product product1 = Product.builder().id(1L).name("Brake Pads").build();
        Product product2 = Product.builder().id(2L).name("Oil Filter").build();

        PurchaseOrderItem item1 = PurchaseOrderItem.builder()
                .product(product1)
                .quantityOrdered(10)
                .unitCost(new BigDecimal("45.00"))
                .lineTotal(new BigDecimal("450.00"))
                .build();

        PurchaseOrderItem item2 = PurchaseOrderItem.builder()
                .product(product2)
                .quantityOrdered(5)
                .unitCost(new BigDecimal("20.00"))
                .lineTotal(new BigDecimal("100.00"))
                .build();

        purchaseOrder.addItem(item1);
        purchaseOrder.addItem(item2);
        purchaseOrder.recalculateTotals();

        assertThat(purchaseOrder.getSubtotal()).isEqualByComparingTo(new BigDecimal("550.00"));
        // Total = subtotal + tax + shipping = 550 + 50 + 25 = 625
        assertThat(purchaseOrder.getTotalAmount()).isEqualByComparingTo(new BigDecimal("625.00"));
    }

    @Test
    @DisplayName("Should recalculate totals with no items")
    void shouldRecalculateTotalsWithNoItems() {
        purchaseOrder.recalculateTotals();

        assertThat(purchaseOrder.getSubtotal()).isEqualByComparingTo(BigDecimal.ZERO);
        // Total = 0 + 50 + 25 = 75
        assertThat(purchaseOrder.getTotalAmount()).isEqualByComparingTo(new BigDecimal("75.00"));
    }
}
