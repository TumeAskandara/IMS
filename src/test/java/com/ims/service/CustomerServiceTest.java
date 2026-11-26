package com.ims.service;

import com.ims.dto.customer.CustomerDTO;
import com.ims.dto.customer.CustomerRequest;
import com.ims.entity.Branch;
import com.ims.entity.Customer;
import com.ims.enums.CustomerStatus;
import com.ims.enums.CustomerType;
import com.ims.exception.ResourceNotFoundException;
import com.ims.repository.BranchRepository;
import com.ims.repository.CustomerRepository;
import com.ims.repository.SaleRepository;
import com.ims.repository.UserRepository;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private BranchRepository branchRepository;

    @Mock
    private SaleRepository saleRepository;

    @Mock
    private MessageService messageService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private CustomerService customerService;

    private Branch branch;
    private Customer customer;
    private CustomerRequest customerRequest;

    @BeforeEach
    void setUp() {
        branch = Branch.builder()
                .id(1L)
                .code("BR01")
                .name("Main Branch")
                .build();

        customer = Customer.builder()
                .id(1L)
                .customerId("CUST-00001")
                .name("John Doe")
                .phone("+237600000000")
                .email("john@example.com")
                .address("123 Main St")
                .city("Douala")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .creditLimit(new BigDecimal("500000"))
                .currentDebt(BigDecimal.ZERO)
                .lifetimeValue(BigDecimal.ZERO)
                .totalPurchases(0)
                .branch(branch)
                .build();

        customerRequest = new CustomerRequest();
        customerRequest.setName("John Doe");
        customerRequest.setPhone("+237600000000");
        customerRequest.setEmail("john@example.com");
        customerRequest.setAddress("123 Main St");
        customerRequest.setCity("Douala");
        customerRequest.setCustomerType("RETAIL");
        customerRequest.setCreditLimit(new BigDecimal("500000"));
        customerRequest.setBranchId(1L);
    }

    @Nested
    @DisplayName("Create Customer")
    class CreateCustomer {

        @Test
        @DisplayName("Should create customer successfully")
        void shouldCreateCustomerSuccessfully() {
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(customerRepository.existsByEmail("john@example.com")).thenReturn(false);
            when(customerRepository.existsByPhone("+237600000000")).thenReturn(false);
            when(customerRepository.count()).thenReturn(0L);
            when(customerRepository.save(any(Customer.class))).thenReturn(customer);

            CustomerDTO result = customerService.createCustomer(customerRequest);

            assertThat(result).isNotNull();
            assertThat(result.getName()).isEqualTo("John Doe");
            assertThat(result.getEmail()).isEqualTo("john@example.com");
            assertThat(result.getBranchId()).isEqualTo(1L);

            verify(customerRepository).save(any(Customer.class));
            verify(auditLogService).logCreate(eq("Customer"), eq(1L), anyMap());
        }

        @Test
        @DisplayName("Should throw when branch not found")
        void shouldThrowWhenBranchNotFound() {
            when(branchRepository.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> customerService.createCustomer(customerRequest))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Should throw when email already exists")
        void shouldThrowWhenEmailExists() {
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(customerRepository.existsByEmail("john@example.com")).thenReturn(true);
            when(messageService.getMessage("user.emailexists")).thenReturn("Email already exists");

            assertThatThrownBy(() -> customerService.createCustomer(customerRequest))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Email already exists");
        }

        @Test
        @DisplayName("Should throw when phone already exists")
        void shouldThrowWhenPhoneExists() {
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(customerRepository.existsByEmail("john@example.com")).thenReturn(false);
            when(customerRepository.existsByPhone("+237600000000")).thenReturn(true);

            assertThatThrownBy(() -> customerService.createCustomer(customerRequest))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("phone number already exists");
        }

        @Test
        @DisplayName("Should create customer with default zero credit limit")
        void shouldCreateWithDefaultCreditLimit() {
            customerRequest.setCreditLimit(null);
            when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
            when(customerRepository.existsByEmail("john@example.com")).thenReturn(false);
            when(customerRepository.existsByPhone("+237600000000")).thenReturn(false);
            when(customerRepository.count()).thenReturn(0L);
            when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
                Customer c = inv.getArgument(0);
                c.setId(2L);
                c.setCustomerId("CUST-00001");
                c.setBranch(branch);
                c.setStatus(CustomerStatus.ACTIVE);
                c.setCustomerType(CustomerType.RETAIL);
                c.setCurrentDebt(BigDecimal.ZERO);
                c.setCreditLimit(BigDecimal.ZERO);
                return c;
            });

            CustomerDTO result = customerService.createCustomer(customerRequest);

            assertThat(result).isNotNull();
            verify(customerRepository).save(argThat(c -> c.getCreditLimit().compareTo(BigDecimal.ZERO) == 0));
        }
    }

    @Nested
    @DisplayName("Get Customer")
    class GetCustomer {

        @Test
        @DisplayName("Should get customer by ID")
        void shouldGetCustomerById() {
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));

            CustomerDTO result = customerService.getCustomerById(1L);

            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(1L);
            assertThat(result.getCustomerId()).isEqualTo("CUST-00001");
        }

        @Test
        @DisplayName("Should throw when customer not found")
        void shouldThrowWhenCustomerNotFound() {
            when(customerRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> customerService.getCustomerById(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Should return paginated customers")
        void shouldReturnPaginatedCustomers() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Customer> page = new PageImpl<>(List.of(customer), pageable, 1);
            when(customerRepository.findAll(pageable)).thenReturn(page);

            Page<CustomerDTO> result = customerService.getAllCustomers(pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
            assertThat(result.getContent().get(0).getName()).isEqualTo("John Doe");
        }

        @Test
        @DisplayName("Should search customers")
        void shouldSearchCustomers() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Customer> page = new PageImpl<>(List.of(customer), pageable, 1);
            when(customerRepository.searchCustomers("john", pageable)).thenReturn(page);

            Page<CustomerDTO> result = customerService.searchCustomers("john", pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
        }

        @Test
        @DisplayName("Should get customers by branch")
        void shouldGetCustomersByBranch() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Customer> page = new PageImpl<>(List.of(customer), pageable, 1);
            when(customerRepository.findByBranchId(1L, pageable)).thenReturn(page);

            Page<CustomerDTO> result = customerService.getCustomersByBranch(1L, pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("Update Customer")
    class UpdateCustomer {

        @Test
        @DisplayName("Should update customer successfully")
        void shouldUpdateCustomerSuccessfully() {
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
            when(customerRepository.save(any(Customer.class))).thenReturn(customer);

            CustomerDTO result = customerService.updateCustomer(1L, customerRequest);

            assertThat(result).isNotNull();
            assertThat(result.getName()).isEqualTo("John Doe");
            verify(auditLogService).logUpdate(eq("Customer"), eq(1L), anyMap(), anyMap());
        }
    }

    @Nested
    @DisplayName("Delete Customer")
    class DeleteCustomer {

        @Test
        @DisplayName("Should delete customer")
        void shouldDeleteCustomer() {
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));

            customerService.deleteCustomer(1L);

            verify(customerRepository).delete(customer);
            verify(auditLogService).logDelete(eq("Customer"), eq(1L), anyMap());
        }
    }

    @Nested
    @DisplayName("Customer Status Changes")
    class StatusChanges {

        @Test
        @DisplayName("Should activate customer")
        void shouldActivateCustomer() {
            customer.setStatus(CustomerStatus.SUSPENDED);
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
            when(customerRepository.save(any(Customer.class))).thenReturn(customer);

            customerService.activateCustomer(1L);

            assertThat(customer.getStatus()).isEqualTo(CustomerStatus.ACTIVE);
        }

        @Test
        @DisplayName("Should suspend customer")
        void shouldSuspendCustomer() {
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
            when(customerRepository.save(any(Customer.class))).thenReturn(customer);

            customerService.suspendCustomer(1L);

            assertThat(customer.getStatus()).isEqualTo(CustomerStatus.SUSPENDED);
        }

        @Test
        @DisplayName("Should blacklist customer")
        void shouldBlacklistCustomer() {
            when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
            when(customerRepository.save(any(Customer.class))).thenReturn(customer);

            customerService.blacklistCustomer(1L);

            assertThat(customer.getStatus()).isEqualTo(CustomerStatus.BLACKLISTED);
        }
    }

    @Nested
    @DisplayName("Credit Limit Check")
    class CreditLimitCheck {

        @Test
        @DisplayName("Should notify managers when credit below 20%")
        void shouldNotifyWhenCreditLow() {
            customer.setCreditLimit(new BigDecimal("100000"));
            customer.setCurrentDebt(new BigDecimal("85000")); // 15% remaining

            when(userRepository.findByBranchAndRole(any(), any())).thenReturn(List.of());

            customerService.checkCreditLimit(customer);

            verify(userRepository).findByBranchAndRole(branch, com.ims.enums.Role.MANAGER);
        }

        @Test
        @DisplayName("Should not notify when credit above 20%")
        void shouldNotNotifyWhenCreditSufficient() {
            customer.setCreditLimit(new BigDecimal("100000"));
            customer.setCurrentDebt(new BigDecimal("50000")); // 50% remaining

            customerService.checkCreditLimit(customer);

            verify(notificationService, never()).createNotification(any(), any(), any(), any(), any());
        }
    }
}
