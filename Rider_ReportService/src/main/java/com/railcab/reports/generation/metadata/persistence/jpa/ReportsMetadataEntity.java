package com.railcab.reports.generation.metadata.persistence.jpa;

import java.time.Instant;

import org.hibernate.annotations.UuidGenerator;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@code ReportsMetadata}. Flat columns exist only for the
 * fields the queue worker/retry scheduler actually filters or claims on; {@code payload} holds
 * the full domain object (source of truth for everything else) via
 * {@link ReportsMetadataJsonConverter}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "reports_metadata")
public class ReportsMetadataEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    @Enumerated(EnumType.STRING)
    private ProcessingStatus processingStatus;

    private Instant queuedAt;
    private Instant executionStartTime;
    private String productName;
    private String reportCode;

    @Enumerated(EnumType.STRING)
    private ReportFormatEnum reportFormat;

    private Boolean retryable;

    @Enumerated(EnumType.STRING)
    private RetryStatus retryStatus;

    private Integer attemptCount;
    private Integer maxRetries;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    private ReportsMetadata payload;

    /**
     * Optimistic-lock guard for the claim CAS: {@code claimQueuedById} fetches, checks
     * processingStatus, mutates, and saves -- {@code @Version} makes a concurrent claim by
     * another worker surface as {@link org.springframework.orm.ObjectOptimisticLockingFailureException}
     * instead of silently overwriting it (a plain fetch-then-save would otherwise race).
     */
    @Version
    private Long version;
}
