package com.ims.service;

import com.ims.dto.request.ProductRequest;
import com.ims.entity.Category;
import com.ims.entity.Product;
import com.ims.exception.BadRequestException;
import com.ims.exception.ResourceNotFoundException;
import com.ims.repository.CategoryRepository;
import com.ims.repository.ProductRepository;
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
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private ProductService productService;

    private Product product;
    private ProductRequest productRequest;
    private Category category;

    @BeforeEach
    void setUp() {
        category = Category.builder()
                .id(1L)
                .name("Brake Parts")
                .build();

        product = Product.builder()
                .id(1L)
                .sku("BRK-001")
                .name("Ceramic Brake Pads")
                .description("High-performance brake pads")
                .brand("Brembo")
                .model("P06039")
                .barcode("1234567890")
                .unitPrice(new BigDecimal("89.99"))
                .costPrice(new BigDecimal("45.00"))
                .unit("Set")
                .reorderLevel(10)
                .minimumStock(5)
                .isActive(true)
                .category(category)
                .build();

        productRequest = new ProductRequest();
        productRequest.setSku("BRK-001");
        productRequest.setName("Ceramic Brake Pads");
        productRequest.setDescription("High-performance brake pads");
        productRequest.setBrand("Brembo");
        productRequest.setModel("P06039");
        productRequest.setBarcode("1234567890");
        productRequest.setUnitPrice(new BigDecimal("89.99"));
        productRequest.setCostPrice(new BigDecimal("45.00"));
        productRequest.setUnit("Set");
        productRequest.setReorderLevel(10);
        productRequest.setMinimumStock(5);
        productRequest.setIsActive(true);
        productRequest.setCategoryId(1L);
    }

    @Nested
    @DisplayName("Create Product")
    class CreateProduct {

        @Test
        @DisplayName("Should create product successfully")
        void shouldCreateProductSuccessfully() {
            when(productRepository.existsBySku("BRK-001")).thenReturn(false);
            when(productRepository.existsByBarcode("1234567890")).thenReturn(false);
            when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
            when(productRepository.save(any(Product.class))).thenReturn(product);

            Product result = productService.createProduct(productRequest);

            assertThat(result).isNotNull();
            assertThat(result.getSku()).isEqualTo("BRK-001");
            assertThat(result.getName()).isEqualTo("Ceramic Brake Pads");
            assertThat(result.getUnitPrice()).isEqualByComparingTo(new BigDecimal("89.99"));

            verify(productRepository).save(any(Product.class));
            verify(auditLogService).logCreate(eq("Product"), eq(1L), anyMap());
        }

        @Test
        @DisplayName("Should throw exception when SKU already exists")
        void shouldThrowWhenSkuExists() {
            when(productRepository.existsBySku("BRK-001")).thenReturn(true);

            assertThatThrownBy(() -> productService.createProduct(productRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("BRK-001");

            verify(productRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should throw exception when barcode already exists")
        void shouldThrowWhenBarcodeExists() {
            when(productRepository.existsBySku("BRK-001")).thenReturn(false);
            when(productRepository.existsByBarcode("1234567890")).thenReturn(true);

            assertThatThrownBy(() -> productService.createProduct(productRequest))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("barcode");

            verify(productRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should create product without category")
        void shouldCreateProductWithoutCategory() {
            productRequest.setCategoryId(null);
            when(productRepository.existsBySku("BRK-001")).thenReturn(false);
            when(productRepository.existsByBarcode("1234567890")).thenReturn(false);
            when(productRepository.save(any(Product.class))).thenReturn(product);

            Product result = productService.createProduct(productRequest);

            assertThat(result).isNotNull();
            verify(categoryRepository, never()).findById(any());
        }
    }

    @Nested
    @DisplayName("Get Product")
    class GetProduct {

        @Test
        @DisplayName("Should get product by ID")
        void shouldGetProductById() {
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));

            Product result = productService.getProductById(1L);

            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(1L);
            assertThat(result.getSku()).isEqualTo("BRK-001");
        }

        @Test
        @DisplayName("Should throw when product not found by ID")
        void shouldThrowWhenNotFoundById() {
            when(productRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> productService.getProductById(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Should get product by SKU")
        void shouldGetProductBySku() {
            when(productRepository.findBySku("BRK-001")).thenReturn(Optional.of(product));

            Product result = productService.getProductBySku("BRK-001");

            assertThat(result.getSku()).isEqualTo("BRK-001");
        }

        @Test
        @DisplayName("Should get product by barcode")
        void shouldGetProductByBarcode() {
            when(productRepository.findByBarcode("1234567890")).thenReturn(Optional.of(product));

            Product result = productService.getProductByBarcode("1234567890");

            assertThat(result.getBarcode()).isEqualTo("1234567890");
        }
    }

    @Nested
    @DisplayName("Get All Products")
    class GetAllProducts {

        @Test
        @DisplayName("Should return paginated products")
        void shouldReturnPaginatedProducts() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Product> page = new PageImpl<>(List.of(product), pageable, 1);
            when(productRepository.findByIsDeletedFalse(pageable)).thenReturn(page);

            Page<Product> result = productService.getAllProducts(pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
            assertThat(result.getContent().get(0).getSku()).isEqualTo("BRK-001");
        }

        @Test
        @DisplayName("Should search products")
        void shouldSearchProducts() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Product> page = new PageImpl<>(List.of(product), pageable, 1);
            when(productRepository.searchProducts("brake", pageable)).thenReturn(page);

            Page<Product> result = productService.searchProducts("brake", pageable);

            assertThat(result.getTotalElements()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("Update Product")
    class UpdateProduct {

        @Test
        @DisplayName("Should update product successfully")
        void shouldUpdateProductSuccessfully() {
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(productRepository.save(any(Product.class))).thenReturn(product);
            when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));

            Product result = productService.updateProduct(1L, productRequest);

            assertThat(result).isNotNull();
            verify(productRepository).save(any(Product.class));
            verify(auditLogService).logUpdate(eq("Product"), eq(1L), anyMap(), anyMap());
        }

        @Test
        @DisplayName("Should throw when updating with duplicate SKU")
        void shouldThrowWhenUpdatingWithDuplicateSku() {
            productRequest.setSku("EXISTING-SKU");
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(productRepository.existsBySku("EXISTING-SKU")).thenReturn(true);

            assertThatThrownBy(() -> productService.updateProduct(1L, productRequest))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    @Nested
    @DisplayName("Delete Product")
    class DeleteProduct {

        @Test
        @DisplayName("Should soft delete product")
        void shouldSoftDeleteProduct() {
            when(productRepository.findById(1L)).thenReturn(Optional.of(product));
            when(productRepository.save(any(Product.class))).thenReturn(product);

            productService.deleteProduct(1L);

            assertThat(product.getIsDeleted()).isTrue();
            verify(productRepository).save(product);
            verify(auditLogService).logDelete(eq("Product"), eq(1L), anyMap());
        }

        @Test
        @DisplayName("Should throw when deleting non-existent product")
        void shouldThrowWhenDeletingNonExistent() {
            when(productRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> productService.deleteProduct(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }
}
