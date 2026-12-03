package com.railcab.reports.generation.manual.queue;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;

import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = ReportsConstants.C014_MERCHANT_REPORT_JOBS)
@CompoundIndexes({
        @CompoundIndex(name = "idx_merchant_report_jobs_claim", def = "{'status': 1, 'queuedAt': 1, '_id': 1}"),
        @CompoundIndex(name = "idx_merchant_report_jobs_batch", def = "{'batchId': 1, 'status': 1}"),
        @CompoundIndex(name = "idx_merchant_report_jobs_product_report", def = "{'productName': 1, 'reportCode': 1, 'status': 1}"),
        @CompoundIndex(name = "idx_merchant_report_jobs_merchant", def = "{'productName': 1, 'merchantId': 1, 'status': 1}")
})
@Data
@NoArgsConstructor
public class MerchantReportJob implements com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


    @Id
    private String id;

    private String batchId;
    private String productName;
    private String reportName;
    private String reportCode;
    private String merchantId;

    private ProcessingStatus status;
    private Instant queuedAt;
    private Instant startedAt;
    private Instant completedAt;
    private Long totalExecutionDurationMs;
    @Indexed(name = "idx_merchant_report_jobs_ttl", expireAfterSeconds = 0)
    private Instant expiresAt;
    private Integer attemptCount;
    private String failureReason;
}
