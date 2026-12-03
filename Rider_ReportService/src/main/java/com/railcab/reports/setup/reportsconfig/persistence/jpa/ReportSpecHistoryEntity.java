package com.railcab.reports.setup.reportsconfig.persistence.jpa;

import java.time.Instant;

import org.hibernate.annotations.UuidGenerator;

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
 * JPA-specific persistence shape for {@code ReportSpecHistory}. The domain model has no
 * identifier field of its own (Mongo assigns an implicit _id) -- this entity has a UUID primary
 * key that never surfaces back onto the domain object.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "report_spec_history")
public class ReportSpecHistoryEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    private String reportCode;
    private String productName;
    private Integer version;

    @Column(columnDefinition = "TEXT")
    private String snapshotJson;

    private String changedBy;
    private Instant changedAt;
    private String changeReason;
}
