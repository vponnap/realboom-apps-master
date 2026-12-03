package com.railcab.reports.constants;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.railcab.reports.exceptions.MalformedRequestException;
import org.apache.coyote.BadRequestException;

import java.util.List;

public class EnumHelper {

    public enum DeliveryChannelEnum {
        SMTP, MAILGUN, SFTP, MOUNT, CLOUD, NMS
    }

    public enum ReportFrequencyEnum {
        DAILY, WEEKLY, MONTHLY,CUSTOM
    }

    public enum DayOfWeekEnum {
        MON, TUE, WED, THU, FRI, SAT, SUN
    }

    public enum ReportGenStatus {
        PENDING, RUNNING, SUCCESS, FAILED
    }

    public enum GraphEnum {
        REPORTS_BY_SLOTS, DELIVERY_CHANNEL_PERFORMANCE, REPORT_TYPE_DISTRIBUTION
    }

    public enum ReportFormatEnum {
        CSV, XLSX, PDF
    }

    public enum XlsxOverflowMode {
        MULTIPLE_FILES, MULTIPLE_SHEETS, CSV_FALLBACK
    }

    public enum ReportExecutionMode {
        MANUAL, SCHEDULER, CUSTOM, ETL
    }

    public enum EtlTriggerMode {
        CALLBACK, SCHEDULED
    }

    public enum DatabaseProvidersEnum {
        MONGO, DATALAKE, DREMIO, SQL, POSTGRES, MYSQL
    }

    public enum MailProvidersEnum {
        SMTP, MAILGUN, CLOUD
    }

    public enum StorageCategoryEnum {
        CLOUD, MOUNT, SFTP
    }

    public enum CloudVendorEnum {
        AWS_S3, AZURE_BLOB, GCP_GCS, ORACLE_OCI, IBM_COS, WASABI, BACKBLAZE_B2, DIGITALOCEAN_SPACES, ALIBABA_OSS
    }

    public enum OperationsEnum {
        FIELDS, COLLECTIONS, DATA, TEST, COUNT_VALIDATION, COUNT_RETRIEVAL
    }

    public enum FileStatusEnum {
        NOT_STARTED, GENERATED, // file created on local FS
        DISTRIBUTION_PENDING, // queued/ready to send
        SENT, // email sent successfully
        UPLOADED, // uploaded to SFTP/CLOUD/MOUNT successfully
        FAILED, // terminal failure (give reason in metadata)
        RETRY_SCHEDULED, // will retry later
        ARCHIVED, // moved to cold storage
        DELETED, // removed/purged
        IN_PROGRESS,
    }

    public enum ProcessingStatus {
        // GENERATED, VALIDATED, ARCHIVED, DELETED, FAILED, IN_PROGRESS,
        QUEUED, IN_PROGRESS, GENERATED, FAILED, CANCELLED, SUCCESS
    }

    public enum DeliveryStatus {
        PENDING, IN_PROGRESS, SENT, UPLOADED, COMPLETED, FAILED, RETRY_SCHEDULED
    }

    public enum CriteriaType {
        AND(0), OR(1);

        private final int code;

        CriteriaType(int code) {
            this.code = code;
        }

        @JsonCreator
        public static CriteriaType fromValue(Object value) {
            if (value instanceof Integer) {
                for (CriteriaType type : values()) {
                    if (type.code == (Integer) value) {
                        return type;
                    }
                }
            }
            if (value instanceof String) {
                try {
                    return CriteriaType.valueOf(((String) value).toUpperCase());
                } catch (IllegalArgumentException ignored) {
                }
            }
            throw new MalformedRequestException("Invalid criteria1: must be 0/1 or AND/OR");
        }

        public int getCode() {
            return code;
        }
    }

    public enum Operator {
        EQUAL, GT, GTE, LT, LTE, LIKE;

        @JsonCreator
        public static Operator fromValue(String value) throws BadRequestException {
            if (value == null)
                return null;
            try {
                return Operator.valueOf(value.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Invalid operator: must be one of [EQUAL, LT, GT, LIKE]");
            }
        }

        @JsonValue
        public String toValue() {
            return this.name();
        }

    }

    public enum SortOrderEnum {
        ASC, DESC;

        @JsonCreator
        public static SortOrderEnum fromValue(String value) {
            if (value == null)
                return null;
            try {
                return SortOrderEnum.valueOf(value.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new MalformedRequestException("Invalid sortOrder: must be ASC or DESC");
            }
        }
    }

    public enum AggregationType {
        AMOUNT, COUNT, SUM, AVG, PERCENT
    }

    public enum ReportTypeEnum {
        GENERAL, SUMMARY, DETAILED_SUMMARY
    }

    public enum DeviceChannel {
        PG
    }

    public enum AcquiringType {
        ONUS, OFFUS
    }

    public enum SettlementType {
        DOMESTIC, INTERNATIONAL
    }

    public enum TransactionType {
        AUTH, INCREMENTAL_PREAUTH, PREAUTHCOMPLETION, REFUND, REVERSAL_TIMED_OUT, REVERSAL, PREAUTH,
        PREAUTHCANCELLATION, PURCHASE, REJECT, VOID
    }

    public enum SummaryTxnType {
        PURCHASE, REJECT, REFUND, REVERSAL, VOID, PREAUTH, REVERSAL_TIMED_OUT, AUTH, INCREMENTAL_PREAUTH,
        PREAUTHCOMPLETION, PREAUTHCANCELLATION
    }

    public enum NetworkType {
        VISA, MC, RUPAY, UPI_NPCI
    }

    public enum TransactionStatus {
        APPROVED, FAILED, REVERSED, DECLINED, INITIATED, REVERSAL, COMPLETED, REFUNDED, VOIDED, REQUEST, EXPIRED
    }

    public enum CronScheduleType {
        SCHEDULE_BUILDER, CRON_EXPRESSION, MANUAL,
    }

    public enum FrequencyEnum {

        LAST_7_DAYS(List.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")),
        CURRENT_MONTH(List.of("WEEK1", "WEEK2", "WEEK3", "WEEK4", "WEEK5")),
        LAST_30_DAYS(List.of("WEEK1", "WEEK2", "WEEK3", "WEEK4", "WEEK5")),
        CURRENT_YEAR(List.of("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")),
        LAST_24_HOURS(List.of("00:00", "03:00", "06:00", "09:00", "12:00", "15:00", "18:00", "21:00")),

        TODAY(List.of("TODAY")), YESTERDAY(List.of("YESTERDAY")),

        CUSTOM(List.of("CUSTOM"));

        private final List<String> code;

        FrequencyEnum(List<String> code) {
            this.code = code;
        }

        @JsonCreator
        public static FrequencyEnum fromValue(String value) {
            if (value == null)
                return null;
            try {
                return FrequencyEnum.valueOf(value.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new MalformedRequestException(ReportsConstants.ERR_INVALID_FREQUENCY_INPUT_PREFIX + value);
            }
        }

        public List<String> getCode() {
            return code;
        }
    }

    public enum ExpectedDateFormatEnum {

        // Date only
        DD_MM_YYYY("dd/MM/yyyy"), DD_MM_YYYY_DASH("dd-MM-yyyy"), YYYY_MM_DD("yyyy/MM/dd"),
        YYYY_MM_DD_DASH("yyyy-MM-dd"), MM_DD_YYYY_SLASH("MM/dd/yyyy"), MMM_DD_YYYY("MMM dd, yyyy"),
        MONTH_DD_YYYY("MMMM dd, yyyy"),

        // Date + Time
        DD_MM_YYYY_HH_MM_SS("dd/MM/yyyy HH:mm:ss"), DD_MM_YYYY_HH_MM("dd/MM/yyyy HH:mm"),
        YYYY_MM_DD_HH_MM_SS("yyyy-MM-dd HH:mm:ss"), YYYY_MM_DD_HH_MM("yyyy-MM-dd HH:mm"),
        MM_DD_YYYY_HH_MM_SS("MM/dd/yyyy HH:mm:ss"), DD_MMM_YYYY_HH_MM_SS("dd-MMM-yyyy HH:mm:ss"),
        DD_MMMM_YYYY_HH_MM_SS("dd-MMMM-yyyy HH:mm:ss"), DD_MM_HH_MM_SS("dd/MM HH:mm:ss"),

        // ISO formats
        ISO_DATE("yyyy-MM-dd"), ISO_DATE_TIME("yyyy-MM-dd'T'HH:mm:ss"),
        ISO_DATE_TIME_MILLIS("yyyy-MM-dd'T'HH:mm:ss.SSS"), ISO_INSTANT_Z("yyyy-MM-dd'T'HH:mm:ss'Z'");

        private final String format;

        ExpectedDateFormatEnum(String format) {
            this.format = format;
        }

        public String getFormat() {
            return format;
        }
    }

    public enum StepStatus {
        STARTED, SUCCESS, FAILED, IN_PROGRESS, SKIPPED, COMPLETED
    }

    public enum ReportExecutionStage {
        /* ---------------- 1.REQUEST & VALIDATION ---------------- */
        REQUEST_RECEIVED, REQUEST_VALIDATION, PRE_EXECUTION_VALIDATION, /*
                                                                         * ---------------- 2.SCHEDULER ----------------
                                                                         */
        CRON_CHECK, /* ---------------- 3.CONFIGURATION ---------------- */
        LOAD_REPORT_SPEC, LOAD_SYSTEM_CONFIGURATION, DELIVERY_CHANNEL_RESOLVED, /*
                                                                                 * ---------------- 4.DATA FETCH
                                                                                 * ----------------
                                                                                 */
        ROW_COUNT_VALIDATION, REPORT_FORMAT_FALLBACK, FETCH_REPORT_DATA, NO_DATA_EXIT, CURSOR_INITIALIZED, RECORD_COUNT_EVALUATION,
        DATA_STREAMING_STARTED, DATA_STREAMING_COMPLETED, /* ---------------- 5.FILE GENERATION ---------------- */
        BUILD_FILE_NAME, GENERATE_REPORT, FILE_SIZE_EVALUATED, /* ---------------- 6.METADATA ---------------- */
        CREATE_METADATA, METADATA_PERSISTED, /* ---------------- 7.DELIVERY ---------------- */
        DELIVERY_START, DELIVERY_STORE_FILE, DELIVERY_COMPLETE, /* ---------------- 8.POST EXECUTION ---------------- */
        UPDATE_EXECUTION_STATS, /* ---------------- 9.RESPONSE ---------------- */
        RESPONSE_PREPARATION, RESPONSE_SENT, /* ---------------- 10.TERMINAL ---------------- */
        COMPLETED, FAILED, EXECUTION_FAILED, DELIVERY_SFTP, DELIVERY_EMAIL
    }

    public enum TemplateOwnerType {
        SYSTEM, PRODUCT, MERCHANT
    }

    public enum MaskingStrategy {
        FULL, PARTIAL, HASH
    }

    public enum ReportOwnerType {
        SYSTEM, PRODUCT
    }

    public enum DataSourceType {
        MONGO, DATALAKE, DREMIO, SQL, POSTGRES, MYSQL
    }

    public enum ReportScope {
        PRODUCT, MERCHANT, BOTH
    }

    public enum RetryStatus {
        NOT_ELIGIBLE, ELIGIBLE, RETRYING, EXHAUSTED, SUCCESS, IN_PROGRESS
    }

    public enum ChartType {
        KPI, BAR, PIE, LINE, AREA, TABLE
    }

    public enum FilterOperator {
        EQ, NE, IN, NOT_IN, IS_NULL, NOT_NULL, CONTAINS, NOT_CONTAINS, STARTS_WITH, ENDS_WITH, GT, GTE, LT, LTE,
        BETWEEN, BEFORE, AFTER, ON, LAST_N_DAYS, IS_TRUE, IS_FALSE
    }

    public enum SaveAction {
        AUTO_SAVE, FINAL_SUBMIT
    }

    public enum FieldDataType {
        DATE, TIME, DATETIME,

        // Semantic / Financial
        ENUM, STRING, INTEGER, DECIMAL, BOOLEAN ,BIGINT,DOUBLE
    }

    public enum FailureCategory {
        DATA, GENERATION, DELIVERY, SYSTEM
    }

    public enum DateFieldType {
        STRING, DATE, DATETIME
    }

    public enum ExecutionStatus {
        REQUEST_RECEIVED, VALIDATION_COMPLETED, IN_PROGRESS, DATA_FETCHED, FILE_GENERATED, FILE_UPLOADED, DELIVERY_SENT,
        COMPLETED, FAILED, SKIPPED,
    }

    public enum TlsMode {
        REQUIRE, DISABLE
    }

    public enum ReportSchedulerName {
        DAILY_REPORT_CRON, WEEKLY_REPORT_CRON, MONTHLY_REPORT_CRON
    }

    public enum InternalExternalEnum {
        INTERNAL, EXTERNAL
    }

    public enum CommunicationEventEnum {
        REPORT_GENERATION_FAILURE, REPORT_GENERATION_STARTED, REPORT_GENERATION_COMPLETED
    }

    public enum FileRetentionPolicyEnum {
        RETAIN_SHORT, RETAIN_NORMAL, RETAIN_LONG, RETAIN_EVER
    }

    public enum MessageType {
        TEXT, SUGGESTIONS, ANALYSIS, ERROR
    }

    public enum JoinType {
        LEFT,
        INNER
    }

    public enum IdempotencyStatus {
        IN_PROGRESS, COMPLETED, FAILED
    }

    public enum MerchantSelectionType {
        ALL,
        SPECIFIC
    }

    public enum MerchantStatus {
        ACTIVE,        // Merchant is live and can process transactions & reports
        INACTIVE,      // Merchant is temporarily disabled (no processing)
        SUSPENDED,     // Merchant blocked due to compliance/fraud issues
        PENDING,       // Merchant onboarding is not yet completed
        DEACTIVATED    // Merchant permanently deactivated
    }
}
