package com.railcab.reports.setup.merchant.persistence.jpa;

import java.time.Instant;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@code MerchantDirectoryEntry}. Every field is a plain
 * column -- the domain model has no nested/complex types, so no JSON blob column is needed here.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "merchant_directory", uniqueConstraints = @UniqueConstraint(name = "uk_merchant_directory_tenant_product_mid", columnNames = {"owner_tenant_id", "product_name", "mid"}))
public class MerchantDirectoryEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    @Column(name = "product_name")
    private String productName;

    private String merchantId;
    private String mid;
    private String merchantName;
    private String subMerchantId;
    private String merchantVpa;
    private String mccCode;
    private String merchantStatus;
    private Boolean orchestrationEnabled;
    private String tenantId;
    private String email;
    private String mobileNumber;
    private String organizationId;
    private String status;
    private Boolean active;
    private String createdBy;
    private Instant createdAt;

    @Builder.Default
    private Boolean isDeleted = false;

    private Integer version;

    @Builder.Default
    private Boolean isLatest = true;

    private Instant deletedAt;
    private String deletedBy;
    private Boolean deprecated;
    private Boolean lastUpdateSemantic;

    @Column(columnDefinition = "TEXT")
    private String changeReason;

    private Boolean validated;
    private String updatedBy;
    private Instant updatedAt;
}
