package com.ims.service;

import com.ims.dto.request.ProductRequest;
import com.ims.entity.Category;
import com.ims.entity.Product;
import com.ims.exception.BadRequestException;
import com.ims.exception.ResourceNotFoundException;
import com.ims.repository.CategoryRepository;
import com.ims.repository.ProductRepository;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final AuditLogService auditLogService;
    private static final DateTimeFormatter SKU_DATE = DateTimeFormatter.ofPattern("yyMMdd");
    private static final String SKU_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    @Transactional(readOnly = true)
    public Page<Product> getAllProducts(Pageable pageable) {
        return productRepository.findByIsDeletedFalse(pageable);
    }

    @Transactional(readOnly = true)
    public Product getProductById(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
    }

    @Transactional(readOnly = true)
    public Product getProductBySku(String sku) {
        return productRepository.findBySku(sku)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "sku", sku));
    }

    @Transactional(readOnly = true)
    public Product getProductByBarcode(String barcode) {
        return productRepository.findByBarcode(barcode)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "barcode", barcode));
    }

    @Transactional(readOnly = true)
    public Page<Product> searchProducts(String search, Pageable pageable) {
        return productRepository.searchProducts(search, pageable);
    }



    @Transactional
    public Product createProduct(Product product, Long categoryId) {
        if (product.getBarcode() != null && productRepository.existsByBarcode(product.getBarcode())) {
            throw new BadRequestException("Product with barcode " + product.getBarcode() + " already exists");
        }

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", "id", categoryId));
        product.setCategory(category);
        product.setSku(generateSku(product.getName()));

        Product saved = productRepository.save(product);
        auditLogService.logCreate("Product", saved.getId(),
                Map.of("sku", saved.getSku(), "name", saved.getName(),
                        "unitPrice", String.valueOf(saved.getUnitPrice())));
        return saved;
    }

    private String generateSku(String name) {
        // strip accents (é -> e), then anything that isn't a letter or digit
        String clean = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("[^A-Za-z0-9]", "")
                .toUpperCase(Locale.ROOT);

        String prefix = clean.isEmpty() ? "PRD" : clean.substring(0, Math.min(3, clean.length()));
        String date = LocalDate.now().format(SKU_DATE);

        String sku;
        do {
            StringBuilder suffix = new StringBuilder(3);
            for (int i = 0; i < 3; i++) {
                suffix.append(SKU_CHARS.charAt(RANDOM.nextInt(SKU_CHARS.length())));
            }
            sku = prefix + "-" + date + "-" + suffix;
        } while (productRepository.existsBySku(sku));

        return sku;
    }

    @Transactional
    public Product updateProduct(Long id, ProductRequest request) {
        Product product = getProductById(id);
        // Capture old values for audit
        Map<String, Object> oldValues = Map.of(
                "sku", product.getSku(), "name", product.getName(),
                "unitPrice", String.valueOf(product.getUnitPrice()),
                "costPrice", String.valueOf(product.getCostPrice()),
                "isActive", String.valueOf(product.getIsActive()));

        if (!product.getSku().equals(request.getSku()) && productRepository.existsBySku(request.getSku())) {
            throw new BadRequestException("Product with SKU " + request.getSku() + " already exists");
        }

        if (request.getBarcode() != null && !request.getBarcode().equals(product.getBarcode()) && 
            productRepository.existsByBarcode(request.getBarcode())) {
            throw new BadRequestException("Product with barcode " + request.getBarcode() + " already exists");
        }

        product.setSku(request.getSku());
        product.setName(request.getName());
        product.setDescription(request.getDescription());
        product.setBrand(request.getBrand());
        product.setModel(request.getModel());
        product.setBarcode(request.getBarcode());
        product.setUnitPrice(request.getUnitPrice());
        product.setCostPrice(request.getCostPrice());
        product.setUnit(request.getUnit());
        product.setReorderLevel(request.getReorderLevel());
        product.setMinimumStock(request.getMinimumStock());
        product.setNotes(request.getNotes());
        product.setImageUrl(request.getImageUrl());
        product.setExpiryDate(request.getExpiryDate());
        product.setIsActive(request.getIsActive());

        if (request.getCategoryId() != null) {
            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Category", "id", request.getCategoryId()));
            product.setCategory(category);
        }

        Product updated = productRepository.save(product);
        Map<String, Object> newValues = Map.of(
                "sku", updated.getSku(), "name", updated.getName(),
                "unitPrice", String.valueOf(updated.getUnitPrice()),
                "costPrice", String.valueOf(updated.getCostPrice()),
                "isActive", String.valueOf(updated.getIsActive()));
        auditLogService.logUpdate("Product", updated.getId(), oldValues, newValues);
        return updated;
    }

    @Transactional
    public void deleteProduct(Long id) {
        Product product = getProductById(id);
        product.setIsDeleted(true);
        productRepository.save(product);
        auditLogService.logDelete("Product", id,
                Map.of("sku", product.getSku(), "name", product.getName()));
    }
}
