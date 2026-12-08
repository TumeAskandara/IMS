package com.ims.service;

import com.ims.dto.request.SaleItemRequest;
import com.ims.dto.request.SaleRequest;
import com.ims.entity.*;
import com.ims.enums.*;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {

    @Mock private SaleRepository saleRepository;
    @Mock private SaleItemRepository saleItemRepository;
    @Mock private ProductRepository productRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private UserRepository userRepository;
    @Mock private BranchInventoryRepository branchInventoryRepository;
    @Mock private StockMovementRepository stockMovementRepository;
    @Mock private CreditAccountRepository creditAccountRepository;
    @Mock private DebtRepository debtRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private ProfitMarginService profitMarginService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private SaleService saleService;

    private Branch branch;
    private User seller;
    private Product product;
    private BranchInventory inventory;
    private Customer customer;
    private SaleRequest saleRequest;
    private Sale sale;

    @BeforeEach
    void setUp() {
        branch = Branch.builder().id(1L).code("BR01").name("Main Branch").build();
        seller = User.builder().id(1L).username("seller1").fullName("Seller One").build();

        product = Product.builder()
                .id(1L).sku("BRK-001").name("Brake Pads")
                .unitPrice(new BigDecimal("89.99"))
                .costPrice(new BigDecimal("45.00"))
                .build();

        inventory = BranchInventory.builder()
                .id(1L).branch(branch).product(product)
                .quantityOnHand(50).quantityReserved(0).quantityAvailable(50)
                .build();

        customer = Customer.builder()
                .id(1L).customerId("CUST-00001").name("John Doe")
                .status(CustomerStatus.ACTIVE)
                .creditLimit(new BigDecimal("500000"))
                .currentDebt(BigDecimal.ZERO)
                .branch(branch)
                .build();

        SaleItemRequest itemReq = new SaleItemRequest();
        itemReq.setProductId(1L);
        itemReq.setQuantity(2);
        itemReq.setUnitPrice(new BigDecimal("89.99"));
        itemReq.setDiscountAmount(BigDecimal.ZERO);

        saleRequest = new SaleRequest();
        saleRequest.setBranchId(1L);
        saleRequest.setPaymentMethod(PaymentMethod.CASH);
        saleRequest.setAmountPaid(new BigDecimal("179.98"));
        saleRequest.setTaxAmount(BigDecimal.ZERO);
        saleRequest.setDiscountAmount(BigDecimal.ZERO);
        saleRequest.setItems(List.of(itemReq));

        sale = Sale.builder()
                .id(1L)
                .invoiceNumber("BR01-INV-2026-00001")
                .branch(branch)
                .seller(seller)
                .saleDate(LocalDateTime.now())
                .subtotal(new BigDecimal("179.98"))
                .taxAmount(BigDecimal.ZERO)
                .discountAmount(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("179.98"))
                .amountPaid(new BigDecimal("179.98"))
                .amountDue(BigDecimal.ZERO)
                .paymentMethod(PaymentMethod.CASH)
                .status(SaleStatus.COMPLETED)
                .saleItems(new ArrayList<>())
                .build();
    }

    private void mockSecurityContext() {
        Authentication auth = mock(Authentication.class);
        SecurityContext secCtx = mock(SecurityContext.class);
        when(secCtx.getAuthentication()).thenReturn(auth);
        when(auth.getName()).thenReturn("seller1");
        SecurityContextHolder.setContext(secCtx);
    }

    @Nested
    @DisplayName("Create Sale")
    class CreateSale {

        @Test
        @DisplayName("Should create cash sale successfully")
        void shouldCreateCashSaleSuccessfully() {
            mockSecurityContext();

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(userRepository.findByUsername("seller1")).thenReturn(Optional.of(seller));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductId(1L, 1L))
                    .thenReturn(Optional.of(inventory));
            when(saleRepository.save(any(Sale.class))).thenReturn(sale);
            lenient().when(saleRepository.getYearlySalesCount(anyLong(), any(LocalDateTime.class))).thenReturn(0L);
            lenient().when(branchInventoryRepository.findByBranchIdAndProductIdForUpdate(1L, 1L))
                    .thenReturn(Optional.of(inventory));

            Sale result = saleService.createSale(saleRequest);

            assertThat(result).isNotNull();
            assertThat(result.getInvoiceNumber()).isEqualTo("BR01-INV-2026-00001");
            assertThat(result.getStatus()).isEqualTo(SaleStatus.COMPLETED);

            verify(saleRepository).save(any(Sale.class));
            verify(auditLogService).logCreate(eq("Sale"), eq(1L), anyMap());
        }

        @Test
        @DisplayName("Should reject sale for blacklisted customer")
        void shouldRejectSaleForBlacklistedCustomer() {
            mockSecurityContext();
            customer.setStatus(CustomerStatus.BLACKLISTED);
            saleRequest.setCustomerId(1L);

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(userRepository.findByUsername("seller1")).thenReturn(Optional.of(seller));
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> saleService.createSale(saleRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("blacklisted");
        }

        @Test
        @DisplayName("Should reject credit sale for suspended customer")
        void shouldRejectCreditSaleForSuspendedCustomer() {
            mockSecurityContext();
            customer.setStatus(CustomerStatus.SUSPENDED);
            saleRequest.setCustomerId(1L);
            saleRequest.setPaymentMethod(PaymentMethod.CREDIT);

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(userRepository.findByUsername("seller1")).thenReturn(Optional.of(seller));
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> saleService.createSale(saleRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("suspended");
        }

        @Test
        @DisplayName("Should reject when insufficient stock")
        void shouldRejectWhenInsufficientStock() {
            mockSecurityContext();
            inventory.setQuantityAvailable(1); // Only 1 available, but requesting 2

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(userRepository.findByUsername("seller1")).thenReturn(Optional.of(seller));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductId(1L, 1L))
                    .thenReturn(Optional.of(inventory));

            assertThatThrownBy(() -> saleService.createSale(saleRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Insufficient stock");
        }

        @Test
        @DisplayName("Should reject negative tax amount")
        void shouldRejectNegativeTaxAmount() {
            mockSecurityContext();
            saleRequest.setTaxAmount(new BigDecimal("-5.00"));

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(userRepository.findByUsername("seller1")).thenReturn(Optional.of(seller));

            assertThatThrownBy(() -> saleService.createSale(saleRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Tax amount cannot be negative");
        }

        @Test
        @DisplayName("Should reject empty items")
        void shouldRejectEmptyItems() {
            mockSecurityContext();
            saleRequest.setItems(List.of());

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(userRepository.findByUsername("seller1")).thenReturn(Optional.of(seller));

            assertThatThrownBy(() -> saleService.createSale(saleRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("at least one item");
        }

        @Test
        @DisplayName("Should reject zero quantity")
        void shouldRejectZeroQuantity() {
            mockSecurityContext();
            SaleItemRequest itemReq = new SaleItemRequest();
            itemReq.setProductId(1L);
            itemReq.setQuantity(0);
            itemReq.setUnitPrice(new BigDecimal("89.99"));
            itemReq.setDiscountAmount(BigDecimal.ZERO);
            saleRequest.setItems(List.of(itemReq));

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(userRepository.findByUsername("seller1")).thenReturn(Optional.of(seller));

            assertThatThrownBy(() -> saleService.createSale(saleRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Quantity must be greater than zero");
        }

        @Test
        @DisplayName("Should reject credit sale exceeding credit limit")
        void shouldRejectCreditSaleExceedingLimit() {
            mockSecurityContext();
            customer.setCreditLimit(new BigDecimal("100"));
            customer.setCurrentDebt(BigDecimal.ZERO);
            saleRequest.setCustomerId(1L);
            saleRequest.setPaymentMethod(PaymentMethod.CREDIT);
            saleRequest.setAmountPaid(BigDecimal.ZERO);

            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(userRepository.findByUsername("seller1")).thenReturn(Optional.of(seller));
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(branchInventoryRepository.findByBranchIdAndProductId(1L, 1L))
                    .thenReturn(Optional.of(inventory));

            assertThatThrownBy(() -> saleService.createSale(saleRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Credit limit exceeded");
        }
    }

    @Nested
    @DisplayName("Query Sales")
    class QuerySales {

        @Test
        @DisplayName("Should get sale by ID")
        void shouldGetSaleById() {
            when(saleRepository.findByIdWithItems(1L)).thenReturn(Optional.of(sale));

            Sale result = saleService.getSaleById(1L);

            assertThat(result.getId()).isEqualTo(1L);
        }

        @Test
        @DisplayName("Should throw when sale not found")
        void shouldThrowWhenSaleNotFound() {
            when(saleRepository.findByIdWithItems(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> saleService.getSaleById(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Should get all sales paginated")
        void shouldGetAllSales() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Sale> page = new PageImpl<>(List.of(sale), pageable, 1);
            when(saleRepository.findAllWithItems(pageable)).thenReturn(page);

            Page<Sale> result = saleService.getAllSales(pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
        }

        @Test
        @DisplayName("Should get sales by branch")
        void shouldGetSalesByBranch() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Sale> page = new PageImpl<>(List.of(sale), pageable, 1);
            when(saleRepository.findByBranchIdWithItems(1L, pageable)).thenReturn(page);

            Page<Sale> result = saleService.getSalesByBranch(1L, pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
        }

        @Test
        @DisplayName("Should get sales by status")
        void shouldGetSalesByStatus() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Sale> page = new PageImpl<>(List.of(sale), pageable, 1);
            when(saleRepository.findByStatusWithItems(SaleStatus.COMPLETED, pageable)).thenReturn(page);

            Page<Sale> result = saleService.getSalesByStatus(SaleStatus.COMPLETED, pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
        }
    }
}
