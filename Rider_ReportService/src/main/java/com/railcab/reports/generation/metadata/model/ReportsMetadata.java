package com.railcab.reports.generation.metadata.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.railcab.reports.constants.EnumHelper;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.google.auto.value.AutoValue.Builder;
import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.MailProvidersEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Document(collection = ReportsConstants.C005REPORTSMETADATA)
@CompoundIndexes({
		@CompoundIndex(name = "idx_reportsmetadata_queue_status_id", def = "{'processingStatus': 1, '_id': 1}"),
		@CompoundIndex(name = "idx_reportsmetadata_queue_status_queued_at", def = "{'processingStatus': 1, 'queuedAt': 1, '_id': 1}"),
		@CompoundIndex(name = "idx_reportsmetadata_active_report", def = "{'processingStatus': 1, 'productName': 1, 'reportCode': 1}"),
		@CompoundIndex(name = "idx_reportsmetadata_stale_progress", def = "{'processingStatus': 1, 'executionStartTime': 1}")
})
@Data
@EqualsAndHashCode(callSuper = false)
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true, allowGetters = true)
public class ReportsMetadata implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	private static final long serialVersionUID = -2344530989774520757L;
	/*
	 * ========================= CORE IDENTIFIERS =========================
	 */

	@JsonPropertyDescription("Unique identifier of the report execution record")
	@Id
	private String id;

	@JsonPropertyDescription("Name of the product to which this report belongs")
	private String productName;

	@JsonPropertyDescription("Human-readable name of the report")
	private String reportName;

	@JsonPropertyDescription("Generated file name of the report output")
	private String fileName;

	@JsonPropertyDescription("Filesystem or storage path where the report file is stored")
	private String filePath;

	/* ========================= REPORT CONFIGURATION ========================= */

	@JsonPropertyDescription("Format in which the report is generated (e.g., PDF, CSV, XLS)")
	private ReportFormatEnum reportFormat;

	/*
	 * =========== STORAGE & DELIVERY CHANNELS ==============
	 */

	@JsonPropertyDescription("Storage channel category requested at execution time indicating where the report output should be stored (e.g., S3, SFTP, LOCAL)")
	private StorageCategoryEnum fileStorageChannel;

	@JsonPropertyDescription("Actual mail provider used for delivering the generated report after system resolution (e.g., SMTP, MAILGUN)")
	private String deliveryChannel;

	/* ========================= EXECUTION STATUS ========================= */

	@JsonPropertyDescription("Current file generation status (e.g., GENERATED, FAILED)")
	private FileStatusEnum fileStatus;

	@JsonPropertyDescription("Overall processing status of the report execution")
	private ProcessingStatus processingStatus;

	// @JsonPropertyDescription("Delivery status of the generated report file")
	// private DeliveryStatus fileStorageStatus;

	@JsonPropertyDescription("Delivery status of the generated report file")
	private DeliveryStatus deliveryStatus;

	@JsonPropertyDescription("Reason for failure if report execution or delivery failed")
	private String failureReason;

	@JsonPropertyDescription("Failure code for user-facing errors (e.g., NO_DATA, CONFIG_MISSING)")
	private String failureCode;

	/*
	 * =========== TIME TRACKING (HIGH LEVEL) ===============
	 */

	@JsonPropertyDescription("Date on which the report file was generated")
	private String fileGeneratedDate;

	@JsonPropertyDescription("Time at which the report file was generated")
	private String fileGeneratedTime;

	@JsonPropertyDescription("Timestamp when report execution started")
	private Instant executionStartTime;

	@JsonPropertyDescription("Timestamp when report execution completed")
	private Instant executionEndTime;

	@JsonPropertyDescription("Timestamp when report entered the execution queue")
	private Instant queuedAt;

	@JsonPropertyDescription("Total execution duration in milliseconds")
	private Long totalExecutionDurationMs;

	/* ========================= PERFORMANCE METRICS ========================= */

	@JsonPropertyDescription("Total number of records processed in the report")
	private Long totalRecordsProcessed;

	@JsonPropertyDescription("Size of the generated report file in bytes")
	private Long fileSizeBytes;

	@JsonPropertyDescription("Time spent reading data from MongoDB in milliseconds")
	private Long mongoReadDurationMs;

	@JsonPropertyDescription("Time taken to generate the report file in milliseconds")
	private Long fileGenerationDurationMs;

	@JsonPropertyDescription("Time spent on communication or delivery in milliseconds")
	private Long communicationDurationMs;

	/* ========================= RETRY & ATTEMPTS ========================= */

	@JsonPropertyDescription("Number of execution attempts made for this report")
	private Integer attemptCount;

	@JsonPropertyDescription("Maximum number of retries allowed for this execution")
	private Integer maxRetries;

	@JsonPropertyDescription("Indicates whether this execution is eligible for retry")
	private Boolean retryable;

	/* ========================= EXECUTION CONTEXT ========================= */

	@JsonPropertyDescription("Source that triggered the report execution (SCHEDULER, MANUAL, USER) Who / what category?")
	private String triggeredBy;

	@JsonPropertyDescription("User identifier who manually triggered the report execution")
	private String triggeredByUser;

	@JsonPropertyDescription("Name of the scheduler that triggered the report execution Which scheduler/job exactly?")
	private String schedulerName;

	@JsonPropertyDescription("Name of the node (Pod or VM) where the report execution ran")
	private String nodeName;

	@JsonPropertyDescription("Unique instance identifier of the executing service")
	private String instanceId;

	/* ========================== LIFECYCLE (DETAILED) ========================= */
	/* Minute-by-minute execution lifecycle. This is the MOST IMPORTANT part */

	@JsonPropertyDescription("Detailed step-by-step execution lifecycle of the report")
	private List<ReportExecutionStep> executionSteps;

	/* ========================= FREE FORM CONTEXT ========================= */
	/* Filters, date range, tenantId, etc. */

	@JsonPropertyDescription("Dynamic execution context including filters, date range, and tenant information")
	private Map<String, Object> executionContext;

	/*
	 * =================== REPORT DEFINITION SNAPSHOT ==================
	 */

	@JsonPropertyDescription("Stable system identifier of the report definition used during execution")
	private String reportCode;

	@JsonPropertyDescription("Version of the report definition used during execution")
	private Integer reportVersion;

	/* ========================= TEMPLATE SNAPSHOT ========================= */

	@JsonPropertyDescription("Stable system identifier for the template used during execution")
	private String templateCode;

	@JsonPropertyDescription("Version of the template used during execution")
	private Integer templateVersion;

	/* ========================= EXECUTION TYPE ========================= */

	@JsonPropertyDescription("Execution mode of the report: REPORT_RUN, PREVIEW, or REPROCESS")
	private String executionType;

	/* ========================= RETRY & PERFORMANCE ========================= */

	@JsonPropertyDescription("Current retry lifecycle status of the report execution (e.g., ELIGIBLE, RETRYING, EXHAUSTED)")
	private RetryStatus retryStatus;

	@JsonPropertyDescription("Throughput achieved during this report execution measured in transactions per second")
	private double tps;

	/*
	 * ============= EXECUTOR / CONCURRENCY CONTEXT ==================
	 */

	@JsonPropertyDescription("Name of the executor pool that performed report file generation")
	private String generationExecutorName;

	@JsonPropertyDescription("Total number of threads configured in the report generation executor at time of execution")
	private Integer generationExecutorThreads;

	@JsonPropertyDescription("Total number of threads configured in the dispatch executor at time of execution")
	private Integer dispatchExecutorThreads;

	@JsonPropertyDescription("Total number of threads configured in the MongoDB fetch executor at time of execution")
	private Integer mongoExecutorThreads;

	@JsonPropertyDescription("Number of semaphore permits available when report execution started")
	private Integer semaphorePermitsAtStart;

	/*
	 * ============= OBSERVABILITY / TRACE CONTEXT ================
	 */

	@JsonPropertyDescription("Correlation identifier used to track this execution across logs and services")
	private String correlationId;

	@JsonPropertyDescription("Distributed tracing identifier associated with this report execution")
	private String traceId;

	@JsonPropertyDescription("Identifier of the parent request or job that initiated this report execution")
	private String parentRequestId;

	/*
	 * ========================= SKIP / LOCK RELATED DATA =========================
	 */

	@JsonPropertyDescription("Indicates whether this report execution was skipped due to an already acquired lock")
	private Boolean skippedDueToLock;

	@JsonPropertyDescription("Reason explaining why the report execution was skipped")
	private String skipReason;

	/*
	 * =========== THROTTLING / PERFORMANCE METRICS ============
	 */

	@JsonPropertyDescription("Number of records that were throttled during execution due to system limits")
	private Long throttledRecords;

	@JsonPropertyDescription("Maximum batch size used while streaming data for this report execution")
	private Long maxBatchSizeUsed;

	@JsonPropertyDescription("Number of slow processing records detected during report generation")
	private Long slowRecordsCount;

	private Boolean cancellationRequested;
	private Instant cancellationRequestedAt;

	// progress
	private Long estimatedTotalRecords;
	private Long recordsProcessed;

	// ETA
	private Long estimatedRemainingMs;
	private Instant etaTimestamp;

	// throughput
	private Double avgTps;

	// private boolean notificationSent;

	private Instant CompletedAt;

	private String merchantId;

	@JsonPropertyDescription("Frequency at which the report is scheduled to run.")
	private EnumHelper.ReportFrequencyEnum reportFrequency;

	@JsonPropertyDescription("Frequency configured on the report definition at execution time.")
	private EnumHelper.ReportFrequencyEnum configuredReportFrequency;

	@JsonPropertyDescription("Scheduler frequency that triggered this execution. Present only for scheduler-triggered reports.")
	private EnumHelper.ReportFrequencyEnum schedulerFrequency;

	@JsonPropertyDescription("Configured frequency used for manual executions. Present only for manually triggered reports without custom filters.")
	private EnumHelper.ReportFrequencyEnum manualFrequency;

	@JsonPropertyDescription("Configured frequency of the report when a custom-filter execution was triggered. Present only for custom-filter executions.")
	private EnumHelper.ReportFrequencyEnum customFrequency;

	@JsonPropertyDescription("Frequency-based data period applied during data fetch. Null when explicit filters or full collection fetch are used.")
	private EnumHelper.ReportFrequencyEnum dataPeriodFrequency;

	@JsonPropertyDescription("Indicates whether the source report was visible to all users at execution time.")
	private Boolean visibleToAll;

	@JsonPropertyDescription("Departments allowed to view this generated report at execution time.")
	private List<String> allowedDepartments;

	@JsonPropertyDescription("User groups allowed to view this generated report at execution time.")
	private List<String> allowedUserGroups;

	@JsonPropertyDescription("Specific user identifiers allowed to view this generated report at execution time.")
	private List<String> allowedUsers;

	@JsonPropertyDescription("Roles allowed to view this generated report at execution time.")
	private List<String> allowedRoles;

}
