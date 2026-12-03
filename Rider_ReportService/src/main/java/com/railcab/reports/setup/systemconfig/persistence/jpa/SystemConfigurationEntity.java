package com.railcab.reports.setup.systemconfig.persistence.jpa;

import org.hibernate.annotations.UuidGenerator;

import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@code SystemConfiguration}. Flat columns exist only for
 * the fields the service layer actually filters on; {@code payload} holds the full domain
 * object (source of truth for everything else) via {@link SystemConfigurationJsonConverter}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "system_configuration")
public class SystemConfigurationEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    @Column(nullable = false, length = 100)
    private String productName;

    @Builder.Default
    private Boolean isDeleted = false;

    private Boolean active;

    private String merchantConfigEndpoint;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    private SystemConfiguration payload;
}
