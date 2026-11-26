package com.ims.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ims.tenant.TenantContext;
import com.ims.tenant.TenantViolationException;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.TenantId;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * Base class of every company-owned (tenant-scoped) table.
 *
 * <p>The {@code company_id} column is managed entirely by Hibernate ({@link TenantId}):
 * it is filled in on insert from the current {@link TenantContext}, it is appended to every
 * query (JPQL, Criteria and derived Spring Data queries), and it can never be updated.
 * Application code must never set it by hand.</p>
 */
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    @TenantId
    @Column(name = "company_id", nullable = false, updatable = false)
    @JsonIgnore
    private Long companyId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private String createdBy;

    @LastModifiedBy
    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "is_deleted")
    private Boolean isDeleted = false;

    /**
     * Refuse to write company data when no company is active on the current thread.
     */
    @PrePersist
    void requireTenantOnInsert() {
        if (TenantContext.get() == null) {
            throw new TenantViolationException("Cannot save company data without an active company context");
        }
    }

    /**
     * Defence in depth: Hibernate already filters by company, but if an entity from another
     * company is ever loaded into this one's session (e.g. a lookup by primary key), fail
     * closed instead of returning another company's data.
     */
    @PostLoad
    void requireSameTenantOnLoad() {
        Long current = TenantContext.getOrNone();
        if (companyId != null && !companyId.equals(current)) {
            throw new TenantViolationException("Resource does not belong to the current company");
        }
    }
}
