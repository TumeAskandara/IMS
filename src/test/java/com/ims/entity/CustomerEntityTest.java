package com.ims.entity;

import com.ims.enums.CustomerStatus;
import com.ims.enums.CustomerType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.*;

class CustomerEntityTest {

    private Customer customer;

    @BeforeEach
    void setUp() {
        customer = Customer.builder()
                .id(1L)
                .customerId("CUST-00001")
                .name("John Doe")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .creditLimit(new BigDecimal("100000"))
                .currentDebt(BigDecimal.ZERO)
                .lifetimeValue(BigDecimal.ZERO)
                .totalPurchases(0)
                .build();
    }

    @Test
    @DisplayName("Should calculate available credit")
    void shouldCalculateAvailableCredit() {
        customer.setCurrentDebt(new BigDecimal("30000"));

        BigDecimal available = customer.getAvailableCredit();

        assertThat(available).isEqualByComparingTo(new BigDecimal("70000"));
    }

    @Test
    @DisplayName("Should check if can purchase on credit")
    void shouldCheckCanPurchaseOnCredit() {
        customer.setCurrentDebt(new BigDecimal("30000"));

        assertThat(customer.canPurchaseOnCredit(new BigDecimal("50000"))).isTrue();
        assertThat(customer.canPurchaseOnCredit(new BigDecimal("80000"))).isFalse();
    }

    @Test
    @DisplayName("Should not allow credit purchase for inactive customer")
    void shouldNotAllowCreditForInactive() {
        customer.setStatus(CustomerStatus.SUSPENDED);

        assertThat(customer.canPurchaseOnCredit(new BigDecimal("1000"))).isFalse();
    }

    @Test
    @DisplayName("Should add debt")
    void shouldAddDebt() {
        customer.addDebt(new BigDecimal("25000"));

        assertThat(customer.getCurrentDebt()).isEqualByComparingTo(new BigDecimal("25000"));
    }

    @Test
    @DisplayName("Should reduce debt")
    void shouldReduceDebt() {
        customer.setCurrentDebt(new BigDecimal("50000"));
        customer.reduceDebt(new BigDecimal("20000"));

        assertThat(customer.getCurrentDebt()).isEqualByComparingTo(new BigDecimal("30000"));
    }

    @Test
    @DisplayName("Should not reduce debt below zero")
    void shouldNotReduceDebtBelowZero() {
        customer.setCurrentDebt(new BigDecimal("10000"));
        customer.reduceDebt(new BigDecimal("50000"));

        assertThat(customer.getCurrentDebt()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("Should update purchase stats")
    void shouldUpdatePurchaseStats() {
        customer.updatePurchaseStats(new BigDecimal("50000"));

        assertThat(customer.getLifetimeValue()).isEqualByComparingTo(new BigDecimal("50000"));
        assertThat(customer.getTotalPurchases()).isEqualTo(1);
        assertThat(customer.getLastPurchaseDate()).isNotNull();
    }

    @Test
    @DisplayName("Should accumulate lifetime value")
    void shouldAccumulateLifetimeValue() {
        customer.updatePurchaseStats(new BigDecimal("30000"));
        customer.updatePurchaseStats(new BigDecimal("20000"));

        assertThat(customer.getLifetimeValue()).isEqualByComparingTo(new BigDecimal("50000"));
        assertThat(customer.getTotalPurchases()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should check active status")
    void shouldCheckActiveStatus() {
        assertThat(customer.isActive()).isTrue();

        customer.setStatus(CustomerStatus.BLACKLISTED);
        assertThat(customer.isActive()).isFalse();
    }

    @Test
    @DisplayName("Should check outstanding debt")
    void shouldCheckOutstandingDebt() {
        assertThat(customer.hasOutstandingDebt()).isFalse();

        customer.setCurrentDebt(new BigDecimal("5000"));
        assertThat(customer.hasOutstandingDebt()).isTrue();
    }
}
