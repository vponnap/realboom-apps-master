package com.railcab.reports.setup.reportsconfig.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.Size;
import org.springframework.scheduling.support.CronExpression;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.AcquiringType;
import com.railcab.reports.constants.EnumHelper.AggregationType;
import com.railcab.reports.constants.EnumHelper.CronScheduleType;
import com.railcab.reports.constants.EnumHelper.DataSourceType;
import com.railcab.reports.constants.EnumHelper.DayOfWeekEnum;
import com.railcab.reports.constants.EnumHelper.DeviceChannel;
import com.railcab.reports.constants.EnumHelper.ExpectedDateFormatEnum;
import com.railcab.reports.constants.EnumHelper.MailProvidersEnum;
import com.railcab.reports.constants.EnumHelper.NetworkType;
import com.railcab.reports.constants.EnumHelper.ReportExecutionMode;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportOwnerType;
import com.railcab.reports.constants.EnumHelper.ReportScope;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.EnumHelper.SettlementType;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.EnumHelper.TransactionType;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.constants.ReportsConstants;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * ReportSpec defines the specification/configuration of a report.
 * 
 * It captures all essential metadata required to generate a report, including:
 * - The data source (MongoDB collection) - Columns to include - Report type
 * (PDF, XLSX, etc.) - Header/footer options and styling - Scheduling/frequency
 * for automated generation - Communication settings (email channels)
 * 
 * Annotations: - @Data: Lombok annotation to generate getters, setters,
 * toString, equals, hashCode - @NoArgsConstructor: Lombok generates a no-arg
 * constructor - @AllArgsConstructor: Lombok generates a constructor with all
 * fields
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@Slf4j
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportSpec {

	@JsonPropertyDescription("List of step indexes that have been completed in the configuration flow. "
			+ "Used to restore UI progress when the configuration is reopened.")
	private List<Integer> stepsCompleted;

	@JsonPropertyDescription("Primary source collection used for single-collection report generation.")
	@NotEmpty(message = "Collection name cannot be empty")
	private String sourceCollection;

	@JsonPropertyDescription("List of database fields selected for report output.")
	@NotEmpty(message = "Report columns cannot be empty")
	private List<@NotEmpty(message = "Column name cannot be empty") String> headerColumns;

	@JsonPropertyDescription("Mapping of database field names to user-friendly column headers.")
	@NotEmpty(message = "Report columns cannot be empty")
	private Map<String, String> customizedHeaderColumns;

	@JsonPropertyDescription("List of sensitive fields that require masking or encryption in the report.")
	@NotEmpty(message = "Encrypt columns cannot be empty")
	private List<@NotEmpty(message = "Column name cannot be empty") String> sensitiveColumns;

	@JsonPropertyDescription("Output format of the report (CSV, XLSX, PDF).")
	@NotNull(message = "Report type is mandatory")
	private ReportFormatEnum reportFormat;

	@JsonPropertyDescription("Optional list of formats to generate for the same report definition. Existing single reportFormat remains the primary/default format.")
	private List<ReportFormatEnum> reportFormats;

	@JsonPropertyDescription("Optional report-level PDF row limit override. Must not exceed the system-level PDF row limit.")
	private Long maxAllowedRowCountForPdf;

	@JsonPropertyDescription("Optional report-level XLSX row limit override. Must not exceed the system-level XLSX row limit.")
	private Long maxAllowedRowCountForXLSX;

	@JsonPropertyDescription("Optional report-level XLSX per-file row limit override used when xlsxOverflowMode is MULTIPLE_FILES.")
	private Long xlsxRowsPerFileLimit;

	@JsonPropertyDescription("Optional report-level XLSX per-sheet row limit override used when xlsxOverflowMode is MULTIPLE_SHEETS.")
	private Long xlsxRowsPerSheetLimit;

	@JsonPropertyDescription("Optional report-level override for XLSX overflow handling. If absent, the system-level mode is used.")
	private XlsxOverflowMode xlsxOverflowMode;

	@JsonPropertyDescription("Field name representing transaction amount used for aggregations.")
	private String amountFieldName;

	@JsonPropertyDescription("Field name representing MDR amount used for aggregations.")
	private String mdrAmountFieldName;

	@JsonPropertyDescription("Field name representing Net amount used for aggregations.")
	private String netAmountFieldName;

	@JsonPropertyDescription("Field name representing Gst amount used for aggregations.")
	private String gstAmountFieldName;

	@JsonPropertyDescription("Field name representing NetPayable amount used for aggregations.")
	private String netPayableAmountFieldName;

	@JsonPropertyDescription("Primary date field used for filtering and grouping report data.")
	private String dateFieldName;

	@JsonPropertyDescription("Primary date fieldType used for filtering and grouping report data.")
	private String dateFieldType;

	/* ================= MULTI-COLLECTION CONFIGURATION ================= */

	@JsonPropertyDescription("List of source collections involved in multi-collection report generation.")
	private List<String> sourceCollections;

	@JsonPropertyDescription("Header column mapping per collection for multi-collection reports.")
	private Map<String, Map<String, String>> multiCollectionHeaderColumns;

	@JsonPropertyDescription("Customized header mappings per collection for multi-collection reports.")
	private Map<String, Map<String, String>> multiCollectionCustomizedHeaderColumns;

	@JsonPropertyDescription("Sensitive fields configuration per collection for multi-collection reports.")
	private Map<String, List<String>> multiCollectionSensitiveColumns;

	@JsonPropertyDescription("Amount field mapping per collection for multi-collection reports.")
	private Map<String, String> multiCollectionAmountFieldName;

	@JsonPropertyDescription("Date field mapping per collection for multi-collection reports.")
	private Map<String, String> multiCollectionDateFieldName;

	@JsonPropertyDescription("Date format expected in the source data.")
	private String dateFormat;

	@JsonPropertyDescription("Enum defining the expected input date format.")
	private ExpectedDateFormatEnum expectedDateFormat;

	@JsonPropertyDescription("Header background color applied in report output.")
	private String headerColor;

	/* ================= SCHEDULING CONFIGURATION ================= */

	@JsonPropertyDescription("Scheduling mechanism used to generate cron expressions.")
	private CronScheduleType cronScheduleType;

	@JsonPropertyDescription("Frequency at which the report is scheduled to run.")
	private ReportFrequencyEnum reportFrequency;

	@JsonPropertyDescription("Frequency used when this report is manually triggered without custom filters.")
	private ReportFrequencyEnum manualFrequency;

	@JsonPropertyDescription("Frequency associated with custom-filter executions of this report.")
	private ReportFrequencyEnum customFrequency;

	@JsonPropertyDescription("Frequency used when this report is triggered by the scheduler.")
	private ReportFrequencyEnum schedulerFrequency;

	@JsonPropertyDescription("Manual execution data range start date, inclusive.")
	private LocalDate manualFromDate;

	@JsonPropertyDescription("Manual execution data range end date, inclusive.")
	private LocalDate manualToDate;

	@JsonPropertyDescription("Runtime custom report data range start date, inclusive. Used for manual/job custom execution.")
	private LocalDate customFromDate;

	@JsonPropertyDescription("Runtime custom report data range end date, inclusive. Used for manual/job custom execution.")
	private LocalDate customToDate;

	@JsonPropertyDescription("Day of week applicable for weekly schedules.")
	private DayOfWeekEnum dayofWeek;

	@JsonPropertyDescription("Day of month applicable for monthly schedules.")
	private String dayOfMonth;

	@JsonPropertyDescription("Time of execution in HH:mm format.")
	private String time;

	@JsonPropertyDescription("Final cron expression used by the scheduler.")
	private String cronExpression;

	@JsonPropertyDescription("Additional schedules for the same report, allowing daily, weekly, and monthly execution together.")
	private List<ReportScheduleConfig> schedules;

	@JsonPropertyDescription("Timezone in which the report schedule should be evaluated")
	@NotNull
	private String scheduleTimeZone; // IANA TZ (America/New_York)

	@JsonPropertyDescription("Business timezone used for date filtering and grouping")
	@NotNull
	private String businessTimeZone;

	/* ================= OUTPUT & DELIVERY ================= */

	@JsonPropertyDescription("Base filename used for generated report files.")
	@NotEmpty(message = "Filename cannot be empty")
	private String outputFileName;

//	@JsonPropertyDescription("Delivery channel used for report distribution (EMAIL, SFTP, S3).")
//	@NotNull(message = "Communication channel is mandatory")
//	private MailProvidersEnum deliveryChannel;

	@JsonPropertyDescription("Delivery channel used for report distribution (EMAIL, SFTP, S3).")
	@NotNull(message = "Communication channel is mandatory")
	private StorageCategoryEnum fileStorageChannel;

	@JsonPropertyDescription("Email subject used when delivery channel is EMAIL.")
	private String emailSubject;

	@JsonPropertyDescription("Primary email recipients for report delivery.")
	private List<String> emailRecipients;

	@JsonPropertyDescription("CC email recipients for report delivery.")
	private List<String> emailCcRecipients;

	/* ================= FILTERING & BUSINESS CONTEXT ================= */

	@JsonPropertyDescription("Payment networks applicable for this report.")
	private List<NetworkType> paymentNetworks;

	@JsonPropertyDescription("Aggregation configurations applied on report data.")
	private List<AggregationType> aggregationTypeConfig;

//	@JsonPropertyDescription("Business rules applied to transactions included in the report.")
//	private List<TransactionRule> transactionRules;

	@JsonPropertyDescription("Device channels applicable for report filtering.")
	private List<DeviceChannel> deviceChannels;

	@JsonPropertyDescription("Acquiring types applicable for this report.")
	private List<AcquiringType> acquiringTypes;

	@JsonPropertyDescription("Settlement types applicable for this report.")
	private List<SettlementType> settlementTypes;

	@JsonPropertyDescription("Transaction types applicable for this report.")
	private List<TransactionType> transactionTypes;

	@JsonPropertyDescription("Transaction types applicable for this report.")
	private List<EnumHelper.SummaryTxnType> summaryTransactionTypes;
	/* ================= TEMPLATE & LAYOUT ================= */

	@JsonPropertyDescription("Code of the template used for rendering the report.")
	private String templateCode;

	@JsonPropertyDescription("Version of the template used for rendering the report.")
	private Integer templateVersion;

	@JsonPropertyDescription("Code of an HTML template (templateKind HTML) used for this report's PDF output instead of "
			+ "the style template. Optional; PDF output only (Excel and CSV keep using templateCode). Send an empty "
			+ "string to clear it.")
	private String htmlTemplateCode;

	@JsonPropertyDescription("Layout type of the report (SUMMARY, DETAIL, AGGREGATED).")
	@NotNull(message = "Report layout type is mandatory")
	private ReportTypeEnum reportType;

	@JsonPropertyDescription("Indicates whether custom columns are enabled for this report.")
	private Boolean customizedColumns;

	@JsonPropertyDescription("Flag indicating whether filters are mandatory for report execution.")
	private boolean filtersRequired;

	@JsonPropertyDescription("Flag indicating whether this is a multi-collection report.")
	private boolean multiCollection;

	@JsonPropertyDescription("List of filters applied during report execution.")
	private List<SearchFilterRequest> filters;

	@JsonPropertyDescription("Execution modes supported by this report configuration.")
	private List<ReportExecutionMode> supportedExecutionModes;

	/* ================= ACCESS CONTROL ================= */

	@JsonPropertyDescription("Indicates whether this report is visible to all users who can access the Reports module.")
	private Boolean visibleToAll;

	@JsonPropertyDescription("Departments allowed to view or execute this report.")
	private List<String> allowedDepartments;

	@JsonPropertyDescription("User groups allowed to view or execute this report.")
	private List<String> allowedUserGroups;

	@JsonPropertyDescription("Specific user identifiers allowed to view or execute this report.")
	private List<String> allowedUsers;

	@JsonPropertyDescription("Roles allowed to view or execute this report.")
	private List<String> allowedRoles;

	/* ================= EXECUTION METRICS ================= */

	@JsonPropertyDescription("Timestamp of the last successful execution of this report.")
	@JsonIgnore
	private Instant lastExecutedAt;

	@JsonPropertyDescription("Total number of times this report has been executed.")
	private long totalRuns;

	@JsonPropertyDescription("Number of successful report executions.")
	private long successCount;

	@JsonPropertyDescription("Success rate percentage based on total executions.")
	private double successRate;

	@JsonPropertyDescription("Stable, system-generated identifier for the report definition.")
	private String reportCode;

	// REPORT IDENTITY & GOVERNANCE (MANDATORY)

	@JsonPropertyDescription("Version of the report definition for backward compatibility and evolution control")
	private Integer version;

	@JsonPropertyDescription("Indicates whether the report is currently active or disabled")
	private Boolean active;

	@JsonPropertyDescription("Marks the report as deprecated without deleting it (soft retirement)")
	private Boolean deprecated;

	// OWNERSHIP & CONTEXT (PRODUCT-LEVEL ONLY)

	@JsonPropertyDescription("Defines the scope of the report (e.g., PRODUCT, MERCHANT, SYSTEM)")
	private ReportScope reportScope;

	@JsonPropertyDescription("Specifies the owner type of the report (e.g., SYSTEM, PRODUCT, MERCHANT)")
	private ReportOwnerType ownerType;

	@JsonPropertyDescription("Unique identifier of the report owner")
	private String ownerId;

	@JsonPropertyDescription("Tenant identifier to which this report belongs")
	private String tenantId;

	// DATA SOURCE ABSTRACTION (PHASE 2)

	@JsonPropertyDescription("Type of data source used to generate the report (e.g., DB, VIEW, API)")
	private DataSourceType dataSourceType;

	@JsonPropertyDescription("Reference to the data source such as collection, view, or table name")
	private String dataSourceRef;

	// REUSABILITY & VISIBILITY (PHASE 1 – Merchant Portal)

	@JsonPropertyDescription("Indicates whether this report can be reused and assigned to multiple merchants")
	private Boolean reusable;

	// MERCHANT VISIBILITY & ASSIGNMENT CONTROL

	@JsonPropertyDescription("Controls whether the report is visible to merchants")
	private Boolean visibleToMerchants;

	@JsonPropertyDescription("Determines if merchants can be assigned this report")
	private Boolean assignableToMerchants;

	@JsonPropertyDescription("Allows merchants to override report configuration if enabled")
	private Boolean allowMerchantOverride;

	// CONDITIONAL EXECUTION (PHASE 5 – SMART SCHEDULING)

	@JsonPropertyDescription("Enables conditional execution based on runtime conditions")
	private Boolean conditionalExecution;

	@JsonPropertyDescription("Minimum number of records required for the report to execute")
	private Long minRecordThreshold;

	@JsonPropertyDescription("Skips report execution if no data is available")
	private Boolean skipIfNoData;

	// AUDIT METADATA (PHASE 3)

	@JsonPropertyDescription("User who created the report")
	private String createdBy;

	@JsonPropertyDescription("Timestamp when the report was created")
	@JsonIgnore
	private Instant createdAt;

	@JsonPropertyDescription("User who last modified the report")
	private String updatedBy;

	@JsonPropertyDescription("Timestamp of the last modification")
	@JsonIgnore
	private Instant updatedAt;

	private Boolean deleted;
	@JsonIgnore
	private Instant deletedAt;
	private String deletedBy;

	private String sortColumn;
	private Double totalAmount;

	private Boolean fetchEntireCollection;

	@JsonPropertyDescription("Flag indicating whether Mongo relational $lookup join is required.")
	private Boolean relationalJoin;

	@JsonPropertyDescription("Base collection to start the aggregation from (e.g., c001).")
    @NotBlank(message = "Base collection cannot be blank")
    private String baseCollection;

    @JsonPropertyDescription("Date field in base collection used for filtering (e.g., txnDate).")
    private String baseDateFieldName;

    @JsonPropertyDescription("Date field type in base collection (e.g., STRING, DATE, INSTANT).")
    private String baseDateFieldType;

	@JsonPropertyDescription("List of join configurations for relational multi-collection reports (max 100).")
	@Size(max = 10, message = "Maximum 10 joins allowed")
	private List<JoinConfig> joins;


	private boolean view;

	private String viewName;

	private boolean isProductSpecific;

	private boolean isMerchantSpecific;

	@JsonPropertyDescription("Feature flag to allow ETL completion callbacks to trigger this report.")
	private Boolean etlEnabled = false;

	@JsonPropertyDescription("When true, a successful ETL callback queues this report through the async report job flow.")
	private Boolean triggerReportOnEtlCompletion = false;

	@JsonPropertyDescription("Optional ETL job name allowed to trigger this report.")
	private String etlJobName;

	@JsonPropertyDescription("Runtime ETL job identifier supplied by the ETL tool for traceability.")
	private String etlJobId;

	private EnumHelper.MerchantSelectionType merchantSelectionType;

	private List<String> merchantIds;

	@JsonPropertyDescription("Runtime batch identifier used to make merchant report output names unique across pods.")
	private String executionBatchId;

	public boolean supportsExecutionMode(ReportExecutionMode mode) {
		return mode == null
				|| supportedExecutionModes == null
				|| supportedExecutionModes.isEmpty()
				|| supportedExecutionModes.contains(mode);
	}

	public boolean hasCustomDateRange() {
		return customFromDate != null && customToDate != null;
	}

	public boolean hasManualDateRange() {
		return manualFromDate != null && manualToDate != null;
	}

	public boolean hasScheduledDateRange() {
		ReportScheduleConfig schedule = activeScheduleWithDateRange();
		return schedule != null;
	}

	public boolean hasExecutionDateRange() {
		return hasCustomDateRange() || hasManualDateRange() || hasScheduledDateRange();
	}

	public LocalDate getExecutionFromDate() {
		if (hasCustomDateRange()) {
			return customFromDate;
		}
		if (hasManualDateRange()) {
			return manualFromDate;
		}
		ReportScheduleConfig schedule = activeScheduleWithDateRange();
		if (schedule != null) {
			return schedule.getScheduledFromDate();
		}
		return null;
	}

	public LocalDate getExecutionToDate() {
		if (hasCustomDateRange()) {
			return customToDate;
		}
		if (hasManualDateRange()) {
			return manualToDate;
		}
		ReportScheduleConfig schedule = activeScheduleWithDateRange();
		if (schedule != null) {
			return schedule.getScheduledToDate();
		}
		return null;
	}

	public void clearExecutionDateRanges() {
		manualFromDate = null;
		manualToDate = null;
		customFromDate = null;
		customToDate = null;
	}

	private ReportScheduleConfig activeScheduleWithDateRange() {
		if (schedules == null || schedules.isEmpty()) {
			return null;
		}
		return schedules.stream()
				.filter(ReportScheduleConfig::isActiveSchedule)
				.filter(ReportScheduleConfig::hasScheduledDateRange)
				.findFirst()
				.orElse(null);
	}

	public void ensureCron() {
		log.debug(ReportsConstants.LOG_REPORTSPEC_ENSURE_CRON, this.outputFileName);
		if (this.schedules != null) {
			this.schedules.stream()
					.filter(ReportScheduleConfig::isActiveSchedule)
					.forEach(ReportScheduleConfig::ensureCron);
		}

		if (this.cronScheduleType == null) {
			log.warn(ReportsConstants.LOG_REPORTSPEC_CRON_NULL, outputFileName);
			return;
		}
		if (CronScheduleType.SCHEDULE_BUILDER.equals(this.cronScheduleType)) {
			log.info(ReportsConstants.LOG_REPORTSPEC_BUILD_AUTO, outputFileName);
			buildCron();
        } else {
			log.info(ReportsConstants.LOG_REPORTSPEC_SKIP_AUTO, this.cronScheduleType, outputFileName);
		}
	}

	public void buildCron() {
		log.debug(ReportsConstants.LOG_REPORTSPEC_BUILD_CRON, this.outputFileName);

		if (this.cronScheduleType == null) {
			log.warn(ReportsConstants.LOG_REPORTSPEC_CRON_NULL, outputFileName);
			return;
		}

		if (time == null || !time.contains(":")) {
			log.error(ReportsConstants.LOG_REPORTSPEC_TIME_INVALID, outputFileName, time);
			throw new IllegalArgumentException(ReportsConstants.ERR_TIME_FORMAT_INVALID);
		}

		String[] timeParts = time.split(":");
		String hour = timeParts[0];
		String minute = timeParts[1];

		log.debug(ReportsConstants.LOG_REPORTSPEC_TIME_PARSED, hour, minute);

		try {
			switch (reportFrequency) {

			case DAILY:
				this.cronExpression = String.format("0 %s %s * * ?", minute, hour);
				break;

			case WEEKLY:
				if (dayofWeek == null) {
					log.error(ReportsConstants.LOG_REPORTSPEC_WEEKLY_DAY_MISSING, outputFileName);
					throw new IllegalArgumentException(ReportsConstants.ERR_WEEKLY_DAY_REQUIRED);
				}
				this.cronExpression = String.format("0 %s %s ? * %s", minute, hour, dayofWeek.name());
				break;

			case MONTHLY:
				if (dayOfMonth == null) {
					log.error(ReportsConstants.LOG_REPORTSPEC_MONTHLY_DAY_MISSING, outputFileName);
					throw new IllegalArgumentException(ReportsConstants.ERR_MONTHLY_DAY_REQUIRED);
				}
				this.cronExpression = String.format("0 %s %s %s * ?", minute, hour, Integer.parseInt(dayOfMonth));
				break;

			default:
				log.error(ReportsConstants.LOG_REPORTSPEC_FREQ_UNSUPPORTED, reportFrequency, outputFileName);
				throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY_TYPE);
			}

			log.info(ReportsConstants.LOG_REPORTSPEC_CRON_BUILT, outputFileName, this.cronExpression);

		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_REPORTSPEC_CRON_BUILD_FAILED, outputFileName, ex.getMessage());
			throw ex;
		}
	}

	public String getCronExpression() {
		return cronExpression;
	}

	public boolean shouldRunNow(LocalDateTime now) {

		if (this.getCronExpression() == null || this.getCronExpression().isBlank()) {
			return false;
		}

		ZoneId zone = (this.scheduleTimeZone != null && !this.scheduleTimeZone.isBlank())
				? ZoneId.of(this.scheduleTimeZone)
				: ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA);

		CronExpression cron = CronExpression.parse(this.getCronExpression());

		LocalDateTime previousMinute = now.minusMinutes(1);

		return cron.next(previousMinute.atZone(zone)).toLocalDateTime().withSecond(0).withNano(0)
				.equals(now.withSecond(0).withNano(0));
	}



}
