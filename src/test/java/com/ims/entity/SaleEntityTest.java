package com.ims.entity;

import com.ims.enums.PaymentMethod;
import com.ims.enums.SaleStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.*;

class SaleEntityTest {

    private Sale sale;

    @BeforeEach
    void setUp() {
        sale = Sale.builder()
                .id(1L)
                .invoiceNumber("BR01-INV-2026-00001")
                .saleDate(LocalDateTime.now())
                .subtotal(new BigDecimal("200.00"))
                .taxAmount(BigDecimal.ZERO)
                .discountAmount(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("200.00"))
                .amountPaid(new BigDecimal("200.00"))
                .amountDue(BigDecimal.ZERO)
                .returnedAmount(BigDecimal.ZERO)
                .paymentMethod(PaymentMethod.CASH)
                .status(SaleStatus.COMPLETED)
                .saleItems(new ArrayList<>())
                .build();
    }

    @Test
    @DisplayName("Should add sale item")
    void shouldAddSaleItem() {
        Product product = Product.builder().id(1L).name("Test Product").build();
        SaleItem item = SaleItem.builder()
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("100.00"))
                .lineTotal(new BigDecimal("200.00"))
                .build();

        sale.addSaleItem(item);

        assertThat(sale.getSaleItems()).hasSize(1);
        assertThat(item.getSale()).isEqualTo(sale);
    }

    @Test
    @DisplayName("Should remove sale item")
    void shouldRemoveSaleItem() {
        Product product = Product.builder().id(1L).name("Test Product").build();
        SaleItem item = SaleItem.builder()
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("100.00"))
                .lineTotal(new BigDecimal("200.00"))
                .build();

        sale.addSaleItem(item);
        sale.removeSaleItem(item);

        assertThat(sale.getSaleItems()).isEmpty();
        assertThat(item.getSale()).isNull();
    }

    @Test
    @DisplayName("Should apply return")
    void shouldApplyReturn() {
        sale.applyReturn(new BigDecimal("50.00"));

        assertThat(sale.getReturnedAmount()).isEqualByComparingTo(new BigDecimal("50.00"));
        assertThat(sale.getStatus()).isEqualTo(SaleStatus.PARTIALLY_RETURNED);
    }

    @Test
    @DisplayName("Should mark as fully returned")
    void shouldMarkAsFullyReturned() {
        sale.applyReturn(new BigDecimal("200.00"));

        assertThat(sale.getReturnedAmount()).isEqualByComparingTo(new BigDecimal("200.00"));
        assertThat(sale.isFullyReturned()).isTrue();
    }

    @Test
    @DisplayName("Should not be fully returned for partial return")
    void shouldNotBeFullyReturnedForPartial() {
        sale.applyReturn(new BigDecimal("100.00"));

        assertThat(sale.isFullyReturned()).isFalse();
    }
}
