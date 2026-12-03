package com.railcab.reports.generation.manual.queue;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = ReportsConstants.C013_MERCHANT_REPORT_BATCHES)
@CompoundIndexes({
        @CompoundIndex(name = "idx_merchant_report_batches_status_created", def = "{'status': 1, 'createdAt': 1, '_id': 1}"),
        @CompoundIndex(name = "idx_merchant_report_batches_product_report", def = "{'productName': 1, 'reportCode': 1, 'status': 1}")
})
@Data
@NoArgsConstructor
public class MerchantReportBatch implements com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


    @Id
    private String id;

    private String productName;
    private String reportName;
    private String reportCode;
    private String username;
    private String selectionType;

    private CommonRequestObject request;
    private ReportSpec reportSpec;

    private ProcessingStatus status;
    private Instant createdAt;
    private Instant buildStartedAt;
    private Instant buildCompletedAt;
    @Indexed(name = "idx_merchant_report_batches_ttl", expireAfterSeconds = 0)
    private Instant expiresAt;
    private int buildCursor;
    private String buildCursorMerchantId;
    private Boolean usingEmbeddedMerchantFallback;
    private int totalMerchants;
    private int queuedMerchants;
    private String failureReason;
}
