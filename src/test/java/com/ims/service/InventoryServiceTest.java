package com.ims.service;

import com.ims.entity.*;
import com.ims.enums.NotificationPriority;
import com.ims.enums.NotificationType;
import com.ims.enums.Role;
import com.ims.enums.StockMovementType;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private BranchInventoryRepository branchInventoryRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private BranchRepository branchRepository;

    @Mock
    private StockMovementRepository stockMovementRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private InventoryService inventoryService;

    private Branch branch;
    private Product product;
    private BranchInventory inventory;

    @BeforeEach
    void setUp() {
        branch = Branch.builder()
                .id(1L)
                .code("BR01")
                .name("Main Branch")
                .build();

        product = Product.builder()
                .id(1L)
                .sku("BRK-001")
                .name("Brake Pads")
                .reorderLevel(10)
                .build();

        inventory = BranchInventory.builder()
                .id(1L)
                .branch(branch)
                .product(product)
                .quantityOnHand(50)
                .quantityReserved(0)
                .quantityAvailable(50)
                .build();
    }

    @Nested
    @DisplayName("Get Branch Inventory")
    class GetBranchInventory {

        @Test
        @DisplayName("Should return branch inventory")
        void shouldReturnBranchInventory() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<BranchInventory> page = new PageImpl<>(List.of(inventory), pageable, 1);
            when(branchRepository.existsById(1L)).thenReturn(true);
            when(branchInventoryRepository.findByBranchId(1L, pageable)).thenReturn(page);

            Page<BranchInventory> result = inventoryService.getBranchInventory(1L, pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
            assertThat(result.getContent().get(0).getQuantityOnHand()).isEqualTo(50);
        }

        @Test
        @DisplayName("Should throw when branch not found")
        void shouldThrowWhenBranchNotFound() {
            Pageable pageable = PageRequest.of(0, 20);
            when(branchRepository.existsById(999L)).thenReturn(false);

            assertThatThrownBy(() -> inventoryService.getBranchInventory(999L, pageable))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Adjust Stock")
    class AdjustStock {

        @Test
        @DisplayName("Should increase stock successfully")
        void shouldIncreaseStock() {
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(inventory));
            when(branchInventoryRepository.save(any(BranchInventory.class))).thenReturn(inventory);

            BranchInventory result = inventoryService.adjustStock(
                    1L, 1L, 20, StockMovementType.PURCHASE, "Restock");

            assertThat(result.getQuantityOnHand()).isEqualTo(70);
            assertThat(result.getQuantityAvailable()).isEqualTo(70);

            verify(stockMovementRepository).save(any(StockMovement.class));
            verify(auditLogService).logAction(eq("Inventory"), eq(1L), eq("STOCK_ADJUSTMENT"), anyString());
        }

        @Test
        @DisplayName("Should decrease stock successfully")
        void shouldDecreaseStock() {
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(inventory));
            when(branchInventoryRepository.save(any(BranchInventory.class))).thenReturn(inventory);

            BranchInventory result = inventoryService.adjustStock(
                    1L, 1L, -10, StockMovementType.ADJUSTMENT, "Damaged items");

            assertThat(result.getQuantityOnHand()).isEqualTo(40);
            verify(stockMovementRepository).save(any(StockMovement.class));
        }

        @Test
        @DisplayName("Should throw when insufficient stock")
        void shouldThrowWhenInsufficientStock() {
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(inventory));

            assertThatThrownBy(() -> inventoryService.adjustStock(
                    1L, 1L, -100, StockMovementType.ADJUSTMENT, "Too much"))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Insufficient stock");
        }

        @Test
        @DisplayName("Should create new inventory record if none exists")
        void shouldCreateNewInventoryRecord() {
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.empty());
            when(branchInventoryRepository.save(any(BranchInventory.class))).thenAnswer(inv -> {
                BranchInventory bi = inv.getArgument(0);
                bi.setId(2L);
                return bi;
            });

            BranchInventory result = inventoryService.adjustStock(
                    1L, 1L, 30, StockMovementType.PURCHASE, "Initial stock");

            assertThat(result.getQuantityOnHand()).isEqualTo(30);
        }

        @Test
        @DisplayName("Should notify on low stock")
        void shouldNotifyOnLowStock() {
            inventory.setQuantityOnHand(12);
            inventory.setQuantityAvailable(12);

            User manager = User.builder().id(1L).fullName("Manager").build();

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(inventory));
            when(branchInventoryRepository.save(any(BranchInventory.class))).thenReturn(inventory);
            when(userRepository.findByBranchAndRole(branch, Role.MANAGER))
                    .thenReturn(List.of(manager));
            when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of());

            // Decrease to below reorder level (10)
            inventoryService.adjustStock(1L, 1L, -5, StockMovementType.ADJUSTMENT, "Sold");

            verify(notificationService, atLeastOnce()).createNotification(
                    eq(1L), eq(NotificationType.LOW_STOCK),
                    eq(NotificationPriority.HIGH), anyString(), anyString());
        }

        @Test
        @DisplayName("Should notify on out of stock")
        void shouldNotifyOnOutOfStock() {
            inventory.setQuantityOnHand(5);
            inventory.setQuantityAvailable(5);

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(inventory));
            when(branchInventoryRepository.save(any(BranchInventory.class))).thenReturn(inventory);
            when(userRepository.findByBranchAndRole(branch, Role.MANAGER)).thenReturn(List.of());
            when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of());

            // Decrease to 0
            inventoryService.adjustStock(1L, 1L, -5, StockMovementType.SALE, "Sold out");

            verify(userRepository).findByBranchAndRole(branch, Role.MANAGER);
        }
    }

    @Nested
    @DisplayName("Get Product Stock")
    class GetProductStock {

        @Test
        @DisplayName("Should return product stock for branch")
        void shouldReturnProductStock() {
            when(branchInventoryRepository.findByBranchIdAndProductId(1L, 1L))
                    .thenReturn(Optional.of(inventory));

            BranchInventory result = inventoryService.getProductStock(1L, 1L);

            assertThat(result.getQuantityOnHand()).isEqualTo(50);
        }

        @Test
        @DisplayName("Should throw when product stock not found")
        void shouldThrowWhenStockNotFound() {
            when(branchInventoryRepository.findByBranchIdAndProductId(1L, 999L))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> inventoryService.getProductStock(1L, 999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Search and Filter Inventory")
    class SearchAndFilter {

        @Test
        @DisplayName("Should search inventory")
        void shouldSearchInventory() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<BranchInventory> page = new PageImpl<>(List.of(inventory), pageable, 1);
            when(branchRepository.existsById(1L)).thenReturn(true);
            when(branchInventoryRepository.searchInventory(1L, "brake", pageable)).thenReturn(page);

            Page<BranchInventory> result = inventoryService.searchInventory(1L, "brake", pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
        }

        @Test
        @DisplayName("Should get low stock items")
        void shouldGetLowStockItems() {
            when(branchInventoryRepository.findLowStockItems(1L)).thenReturn(List.of(inventory));

            List<BranchInventory> result = inventoryService.getLowStockItems(1L);

            assertThat(result).hasSize(1);
        }

        @Test
        @DisplayName("Should get in-stock items")
        void shouldGetInStockItems() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<BranchInventory> page = new PageImpl<>(List.of(inventory), pageable, 1);
            when(branchRepository.existsById(1L)).thenReturn(true);
            when(branchInventoryRepository.findInStockItems(1L, pageable)).thenReturn(page);

            Page<BranchInventory> result = inventoryService.getInStockItems(1L, pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
        }

        @Test
        @DisplayName("Should get out-of-stock items")
        void shouldGetOutOfStockItems() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<BranchInventory> page = new PageImpl<>(List.of(), pageable, 0);
            when(branchRepository.existsById(1L)).thenReturn(true);
            when(branchInventoryRepository.findOutOfStockItems(1L, pageable)).thenReturn(page);

            Page<BranchInventory> result = inventoryService.getOutOfStockItems(1L, pageable);

            assertThat(result.getTotalElements()).isEqualTo(0);
        }
    }
}
