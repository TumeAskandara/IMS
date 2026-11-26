package com.ims.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A company (tenant) that uses the system. Everything else in the database belongs to exactly
 * one company through its {@code company_id} column.
 *
 * <p>This entity is deliberately <b>not</b> tenant-scoped: it is the registry of tenants itself.</p>
 */
@Entity
@Table(name = "companies", uniqueConstraints = {
        @UniqueConstraint(name = "uk_companies_code", columnNames = "code")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Short unique login code, lower case (e.g. "acme"). Users type it when they sign in. */
    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 100)
    private String email;

    @Column(name = "phone_number", length = 20)
    private String phoneNumber;

    @Column(length = 200)
    private String address;

    @Column(length = 100)
    private String city;

    @Column(length = 50)
    private String country;

    // ---- Company-configurable settings --------------------------------------------------

    @Column(nullable = false, length = 10)
    @Builder.Default
    private String currency = "XAF";

    @Column(nullable = false, length = 50)
    @Builder.Default
    private String timezone = "Africa/Douala";

    /** Default tax rate in percent, offered to the front-end when it builds a sale. */
    @Column(name = "default_tax_rate", precision = 5, scale = 2, nullable = false)
    @Builder.Default
    private BigDecimal defaultTaxRate = BigDecimal.ZERO;

    /** Optional text put in front of every invoice number of this company. */
    @Column(name = "invoice_prefix", length = 10)
    private String invoicePrefix;

    @Column(name = "logo_url")
    private String logoUrl;

    // ---- Licence limits set by the platform owner (null = unlimited) --------------------

    @Column(name = "max_branches")
    private Integer maxBranches;

    @Column(name = "max_users")
    private Integer maxUsers;

    // ---- State --------------------------------------------------------------------------

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    /** True only for the built-in company that holds the platform owner's own accounts. */
    @Column(name = "is_platform", nullable = false)
    @Builder.Default
    private Boolean isPlatform = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
