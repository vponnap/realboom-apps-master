package com.railcab.reports.generation.manual.queue.persistence.jpa;

import java.time.Instant;

import org.hibernate.annotations.UuidGenerator;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "merchant_report_job")
public class MerchantReportJobEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    private String batchId;
    private String productName;
    private String reportName;
    private String reportCode;
    private String merchantId;

    @Enumerated(EnumType.STRING)
    private ProcessingStatus status;

    private Instant queuedAt;
    private Instant startedAt;
    private Instant completedAt;
    private Long totalExecutionDurationMs;
    private Instant expiresAt;
    private Integer attemptCount;
    private String failureReason;
}
