package com.railcab.reports.setup.reportsconfig.persistence.jpa;

import java.time.Instant;
import java.util.List;

import org.hibernate.annotations.UuidGenerator;

import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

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
 * JPA-specific persistence shape for {@code ReportsConfiguration}. Mapped to/from the domain
 * class by {@code ReportsConfigurationJpaRepositoryAdapter}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "reports_configuration")
public class ReportsConfigurationEntity {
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

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    private List<ReportSpec> reportSpecifications;

    private String createdBy;
    private Instant createdAt;

    private String updatedBy;
    private Instant updatedAt;

    private Integer version;
    private Boolean active;
    private Boolean deprecated;

    @Builder.Default
    private Boolean isDeleted = false;

    private Instant deletedAt;
    private String deletedBy;
}
