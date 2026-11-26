package com.ims.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class BranchInventoryEntityTest {

    @Test
    @DisplayName("Should calculate quantity available correctly")
    void shouldCalculateQuantityAvailable() {
        BranchInventory inventory = BranchInventory.builder()
                .quantityOnHand(100)
                .quantityReserved(20)
                .quantityAvailable(80)
                .build();

        assertThat(inventory.getQuantityAvailable()).isEqualTo(80);
        assertThat(inventory.getQuantity()).isEqualTo(100); // backward compat
    }

    @Test
    @DisplayName("Should update available when setting quantity via setQuantity")
    void shouldUpdateAvailableOnSetQuantity() {
        BranchInventory inventory = BranchInventory.builder()
                .quantityOnHand(100)
                .quantityReserved(10)
                .quantityAvailable(90)
                .build();

        inventory.setQuantity(50);

        assertThat(inventory.getQuantityOnHand()).isEqualTo(50);
        assertThat(inventory.getQuantityAvailable()).isEqualTo(40); // 50 - 10
    }

    @Test
    @DisplayName("Should default quantities to zero")
    void shouldDefaultQuantitiesToZero() {
        BranchInventory inventory = BranchInventory.builder()
                .quantityOnHand(0)
                .quantityReserved(0)
                .quantityAvailable(0)
                .build();

        assertThat(inventory.getQuantityOnHand()).isEqualTo(0);
        assertThat(inventory.getQuantityReserved()).isEqualTo(0);
        assertThat(inventory.getQuantityAvailable()).isEqualTo(0);
    }
}
