package com.railcab.reports.constants;

import java.util.List;
import java.util.Set;

import com.itextpdf.text.FontFactory;

public final class ReportsConstants {

    // 🔹 Collection or Module Identifiers
    public static final String SHEET_SUMMARY = "Summary";
    public static final String C001SYSTEMCONFIGURATION = "C001";
    public static final String C002CUSTOMFIELDCONFIG = "C002";
    public static final String C003TEMPLATECONFIG = "C003";
    public static final String C004REPORTSCONFIGURATION = "C004";
    public static final String C005REPORTSMETADATA = "C005";
    public static final String C006FILEUPLOADMETADATA = "C006";
    public static final String C007SYSTEMCONFIG_HISTORY = "C007";
    public static final String C008CUSTOMFIELDCONFIG_HISTORY = "C008";
    public static final String C009TEMPLATECONFIG_HISTORY = "C009";
    public static final String C010_REPORTSPEC_HISTORY = "C010";
    public static final String C011_AUDIT_LOG = "C011";
    public static final String C012_MERCHANT_DETAILS = "C012";
    public static final String C013_MERCHANT_REPORT_BATCHES = "C013";
    public static final String C014_MERCHANT_REPORT_JOBS = "C014";
    public static final String C015_TEMPSTORAGE = "C015";
    public static final String C016_NOTIFICATIONS = "C016";
    public static final String C017_REPORT_LOCKS = "C017";
    public static final String C019_SEARCH_CONFIG = "C019";
    public static final String TEMPSTORAGE = "tempStorage";

    // 🔹 SFTP / Encryption Constants
    public static final String CONFIG = "StrictHostKeyChecking";
    public static final String NO = "no";
    public static final String SFTP = "sftp";
    public static final String AES = "AES";
    // ⚠️ Not secure — avoid if possible
    public static final String AES_ECB_PKCS5PADDING = "AES/ECB/PKCS5Padding";
    // ✅ Recommended by Synopsys
    public static final String SHA_256 = "SHA-256";
    public static final String AES_CBC_PKCS5PADDING = "AES/CBC/PKCS5Padding";
    public static final String AES_GCM_PKCS5PADDING = "AES/GCM/PKCS5Padding";
    public static final String UTF_8 = "UTF-8";
    public static final String PRODUCT_NAME = "productName";
    public static final String ID = "_id";
    public static final String IDWITHOUTUNDESCRORE = "id";
    public static final String MAIL_PROVIDER = "mailProvider";
    public static final String STORAGE_PROVIDER = "storageProvider";
    public static final String PROVIDER = "provider";
    public static final String DELIVERY_CHANNEL = "deliveryChannel";
    public static final String STORAGE_CHANNEL = "storageChannel";
    public static final String COLLECTIONNAME = "collectionName";
    public static final String FIELDS = "fields";
    public static final String UNFILTEREDFIELDS = "unfileteredFields";
    public static final String MERCHANT_LIST_FETCH_SUCCESS = "Merchant list fetched successfully";

    // 🔹 Query Validation
    public static final String QUERY_MUST_NOT_BE_NULL = "QUERY_MUST_NOT_BE_NULL";

    // ───────────────────────────────────────────────
    // 🔹 File Upload & Response Messages
    // ───────────────────────────────────────────────
    public static final String FILE_NULL_OR_EMPTY = "File must not be null or empty. Please upload a valid file.";
    public static final String PRODUCT_NAME_NULL_OR_EMPTY = "Product name must not be null or empty.";
    public static final String FILE_STORAGE_FAILED = "File storage failed: metadata returned null.";
    public static final String FILE_STORAGE_ERROR = "File storage error: ";
    public static final String FILE_IO_ERROR = "I/O error occurred while processing the file: ";
    public static final String UNEXPECTED_ERROR = "Unexpected error occurred while uploading the file: ";
    public static final String FILE_UPLOAD_SUCCESS = "File uploaded successfully for product: ";
    public static final String ERR_MISSING_DATA_TYPE = "Missing Datatype";

    // ───────────────────────────────────────────────
    // 🔹 General / Common Constants (optional)
    // ───────────────────────────────────────────────
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";
    public static final String UNKNOWN_ERROR = "An unknown error occurred.";

    public static final String INVALID_REQUEST = "Invalid request. Request body is missing or malformed";
    public static final String FILENAME_EMPTY = "Filename cannot be null or empty";
    public static final String NO_RECORD_FOUND = "No record found for the specified file";
    public static final String NO_RECORD_FOUND_WITH_PRODUCTNAME = "No record found for the specified product name";
    public static final String NO_DATA_FOUND = "No data found";
    public static final String NO_RECORD_FOUND_WITH_ID = "Record not found for the given ID";
    public static final String SEARCH_NO_RECORD_FOUND = "No records match the selected filter criteria. Please adjust your filters and try again";
    public static final String FILE_IN_UPLOAD_STATE = "The file is still in upload state and cannot be downloaded yet";
    public static final String ALL_REPORTS_FETCH_SUCCESS = "All reports fetched successfully";

    // File operation messages
    public static final String FILE_DOWNLOAD_SUCCESS = "File downloaded successfully";
    public static final String FILE_DOWNLOAD_ERROR = "An unexpected error occurred while downloading the file: ";

    // ---------------- Report Download Messages ----------------
    public static final String DOWNLOAD_REQUEST_INVALID = "Invalid report download request.";
    public static final String FILE_PATH_REQUIRED = "File path cannot be null or empty.";
    public static final String STORAGE_INFO_MISSING = "File storage information is missing in system configuration.";
    public static final String FILE_DOWNLOAD_STARTED = "File download initiated successfully.";
    public static final String FILE_DOWNLOAD_FAILED = "Failed to download file from storage.";
    public static final String REPORT_DATA_EMPTY = "No data found for the requested report file.";
    public static final String CHANNEL_NOT_SUPPORTED = "Selected communication channel is not supported.";
    public static final String STORAGE_PROVIDER_NOT_CONFIGURED = "Storage provider configuration missing for product: ";
    public static final String DOWNLOAD_OPERATION_FAILED = "Unexpected error occurred during report download: ";

    // ───────────────────────────────────────────────
    // 🔹 Additional Constants (Newly Added)
    // ───────────────────────────────────────────────

    // Validation & Request
    public static final String PRODUCT_NAME_REQUIRED = "Product name cannot be null or empty.";
    public static final String REPORT_ID_REQUIRED = "Report ID cannot be null or empty.";
    public static final String INVALID_FILE_REFERENCE = "Invalid file reference or metadata.";
    public static final String INVALID_FILE_TYPE = "Invalid file type. Only supported formats are allowed.";

    // Storage & Configuration
    public static final String COMM_CHANNEL_MISSING = "Communication channel is missing for the file: ";
    public static final String SYSTEM_CONFIG_NOT_FOUND = "System configuration not found for product: ";
    public static final String UNSUPPORTED_STORAGE_PROVIDER = "Unsupported storage provider: ";
    public static final String STORAGE_CONFIG_NOT_FOUND = "Storage configuration not found for channel: ";
    public static final String STORAGE_PROVIDER_NOT_FOUND = "Storage provider not configured properly.";

    // File Handling / Operations
    public static final String FILE_ALREADY_EXISTS = "A file with the same name already exists.";
    public static final String FILE_UPLOAD_STARTED = "File upload process initiated.";
    public static final String FILE_PROCESSING_STARTED = "File processing started.";
    public static final String FILE_PROCESSING_COMPLETED = "File processing completed successfully.";
    public static final String FILE_DELETION_SUCCESS = "File deleted successfully.";
    public static final String FILE_DELETION_FAILED = "File deletion failed.";

    // Audit & Logging
    public static final String AUDIT_LOG_CREATED = "Audit log entry created successfully.";
    public static final String AUDIT_LOG_FAILED = "Failed to create audit log entry.";
    public static final String ACTION_NOT_PERMITTED = "User not authorized to perform this action.";

    // General Operations
    public static final String OPERATION_SUCCESS = "Operation completed successfully.";
    public static final String OPERATION_FAILED = "Operation failed due to internal error.";

    public static final String FILE_NOT_FOUND = "File not found in storage.";
    public static final String REPORT_GENERATION_ERROR = "Error generating report: ";
    public static final String REPORT_DOWNLOADING_ERROR = "Error downloading report: ";

    public static final String CSV_GENERATED_COUNT = "csvGeneratedCount";
    public static final String CSV_FAILED_COUNT = "csvFailedCount";
    public static final String XLSX_GENERATED_COUNT = "xlsxGeneratedCount";
    public static final String XLSX_FAILED_COUNT = "xlsxFailedCount";
    public static final String PDF_GENERATED_COUNT = "pdfGeneratedCount";
    public static final String PDF_FAILED_COUNT = "pdfFailedCount";
    public static final String TOTAL_REPORTS_GENERATED = "totalReportsGenerated";
    public static final String TOTAL_REPORTS_FAILED = "totalReportsFailed";

    public static final String AT_0 = "00:00";
    public static final String AT_2 = "02:00";
    public static final String AT_4 = "04:00";
    public static final String AT_6 = "06:00";
    public static final String AT_8 = "08:00";
    public static final String AT_10 = "10:00";
    public static final String AT_12 = "12:00";
    public static final String AT_14 = "14:00";
    public static final String AT_16 = "16:00";
    public static final String AT_18 = "18:00";
    public static final String AT_20 = "20:00";
    public static final String AT_22 = "22:00";
    public static final String DATE = "date";
    public static final String HHMMSS = "HH:mm:ss";
    public static final String YYYYMMDD = "yyyy-MM-dd";
    public static final String YYYYMMDD_HHMMSS = "yyyyMMdd_HHmmss";
    public static final String NAME = "name";
    public static final String SUCCESS = "_SUCCESS";
    public static final String TYPE = "type";
    public static final String AREA = "area";
    public static final String FAILURE = "_FAILURE";
    public static final String LABELS = "labels";
    public static final String ATTACHMENT = "attachment";
    public static final String CSV_EXTENSION = ".csv";
    public static final String XLSX_EXTENSION = ".xlsx";

    public static final String PRODUCT_NAME_ALREADY_EXISTS = "Product name already exists: ";
    public static final String SYSTEMCONFIGURATION_NOT_FOUND_WITH_ID = "SystemConfiguration not found with ID: ";
    public static final String NO_SYSTEMCONFIGURATION_RECORDS_FOUND = "No SystemConfiguration records found.";
    public static final String REPORTSCONFIGURATION_NOT_FOUND_WITH_ID = "ReportsConfiguration not found with ID: ";

    public static final String REPORT_ANALYTICS_FETCH_SUCCESS = "Report analytics fetched successfully.";
    public static final String REPORT_ANALYTICS_FETCH_ERROR = "Error while fetching report analytics.";
    public static final String INVALID_REPORT_NAME = "Invalid report name";
    public static final String REPORT_GENERATION_SUCCESS = "Report generation triggered successfully check in reports Metadata Table";
    public static final String MANUAL_TRIGGER_FAILED = "Manual trigger failed: ";

    public static final String STATUS = "status";
    public static final String DATA = "data";
    public static final String SYSTEM_CONFIG_CREATE_SUCCESS = "System configuration created successfully.";
    public static final String SYSTEM_CONFIG_CREATE_FAILED = "Failed to create system configuration.";
    public static final String SYSTEM_CONFIG_UPDATE_SUCCESS = "System configuration updated successfully.";
    public static final String SYSTEM_CONFIG_UPDATE_FAILED = "Failed to update system configuration.";
    public static final String SYSTEM_CONFIG_ID_REQUIRED = "ID is required for update operation.";
    public static final String REQUEST_BODY_NULL = "Request body or requestObject cannot be null.";
    public static final String NO_RECORDS_FOUND = "No records found for the selected criteria";
    public static final String PRODUCT_NAME_CANNOT_BE_MODIFIED = "Product name cannot be modified during update";

    // ───────────────────────────────────────────────
    // 🔹 System Configuration Fetch Messages
    // ───────────────────────────────────────────────
    public static final String SYSTEM_CONFIG_FETCH_SUCCESS = "All system configurations fetched successfully.";
    public static final String SYSTEM_CONFIG_FETCH_FAILED = "Failed to fetch system configurations.";
    public static final String REQUEST_OBJECT_INVALID = "Invalid request. Request object cannot be null.";
    public static final String PRODUCT_NAMES_FETCH_SUCCESS = "Product names fetched successfully.";
    public static final String PRODUCT_NAMES_FETCH_FAILED = "Failed to fetch product names: ";
    public static final String MISSING_PROVIDER_FIELD_IN_REQUESTOBJECT = "Missing provider field in requestObject";
    public static final String UNSUPPORTED_PROVIDER_TYPE = "Unsupported provider type: ";
    public static final String NO_VALIDATION_LOGIC_FOUND_FOR_PROVIDER = "No validation logic found for provider: ";
    public static final String PRODUCT_NAME_IS_REQUIRED = "Product name is required";
    public static final String NO_DELIVERY_CHANNELS_FOUND_FOR_PRODUCT = "No delivery channels found for product: ";
    public static final String NO_STORAGE_CHANNELS_FOUND_FOR_PRODUCT = "No storage channels found for product: ";
    public static final String DELIVERY_CHANNELS_FETCHED_SUCCESSFULLY = "Delivery channels fetched successfully";
    public static final String STORAGE_CHANNELS_FETCHED_SUCCESSFULLY = "Storage channels fetched successfully";
    public static final String ERROR_FETCHING_DELIVERY_CHANNELS = "Error fetching delivery channels: {}";
    public static final String MEDIATYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    // ───────────────────────────────────────────────
    // 🔹 Database Connection Test Messages
    // ───────────────────────────────────────────────
    public static final String DB_CONNECTION_TEST_SUCCESS = "Database connection tested successfully.";
    public static final String DB_CONNECTION_TEST_FAILED = "Error testing database connection: ";
    public static final String DB_CONFIG_NOT_FOUND_FOR_PRODUCT = "No database configuration found for product: ";
    public static final Object MESSAGE = "Meesage";
    public static final String ALL_REPORTSCONFIG_FETCH_SUCCESS = "All Reports configuration fetched successfully ";

    public static final String CUSTOMFIELDCONFIG_ALREADY_EXISTS_FOR_PRODUCT = "Custom field config already exists for product: ";
    public static final String FAILED_TO_SAVE_CUSTOMFIELDCONFIGS = "Failed to save custom field configs";
    public static final String FAILED_TO_FETCH_CUSTOMFIELDCONFIG_FOR_PRODUCT = "Failed to fetch CustomFieldConfig for product: ";
    public static final String AND_COLLECTION = " and collection: ";
    public static final String CUSTOM_FIELD_CONFIG_SAVED_SUCCESSFULLY = "Custom field config saved successfully";
    public static final String ERROR_SAVING_CUSTOM_FIELD_CONFIG = "Error saving custom field config: ";
    public static final String ID_IS_REQUIRED = "ID is required";
    public static final String NO_CUSTOMFIELDCONFIG_FOUND_FOR_ID = "No custom field config found for ID: ";
    public static final String NO_CUSTOMFIELDCONFIG_FOUND_FOR_PRODUCT = "No custom field config found for product: ";
    public static final String CUSTOMFIELDCONFIG_FETCHED_SUCCESSFULLY_FOR_ID = "Custom field config fetched successfully for ID: ";
    public static final String ERROR_FETCHING_CUSTOMFIELDCONFIG = "Error fetching custom field config: ";
    public static final String ERROR_FETCHING_ALL_CUSTOMFIELDCONFIGS = "Error fetching all custom field configs: ";
    public static final String NO_EXISTING_CUSTOMFIELDCONFIG_FOUND = "No existing custom field config found for product: ";
    public static final String CUSTOMFIELDCONFIG_UPDATED_SUCCESSFULLY = "Custom field config updated successfully for product: ";
    public static final String ALL_CUSTOMFIELDCONFIGS_FETCHED_SUCCESSFULLY = "All custom field configs fetched successfully";
    public static final String ERROR_UPDATING_CUSTOMFIELDCONFIG = "Error updating custom field config: ";
    public static final String CUSTOMFIELDCONFIG_DELETED_SUCCESSFULLY = "Custom field config deleted successfully for ID: ";
    public static final String ERROR_DELETING_CUSTOMFIELDCONFIG = "Error deleting custom field config: ";

    public static final String INVALID_NESTED_JSON = "Invalid nested JSON structure.";
    public static final String NO_DATA_FOUND_FOR_FILTER = "No data found for the applied filters.";
    public static final String OPERATION_FAILED_SEARCH = "Operation failed. Please try again later.";

    private static final long MB = 1024 * 1024;

    public static final long SMTP_MAX_BYTES = 15 * MB;
    public static final long MAILGUN_MAX_BYTES = 20 * MB;

    public static final String KEY_DELIVERY_CHANNEL = "deliveryChannel";
    public static final String KEY_SUCCESS_COUNT = "successCount";
    public static final String KEY_FAILED_COUNT = "failedCount";

    public static final String SERIES_NAME = "name";
    public static final String SERIES_DATA = "data";

    public static final String SERIES_SUCCESS = "Success";
    public static final String SERIES_FAILED = "Failed";

    public static final String TEMPLATE_NAME_REQUIRED = "Template name is required";
    public static final String TEMPLATE_CREATED_SUCCESS = "TemplateConfig created successfully";
    public static final String TEMPLATE_CREATE_ERROR = "Error creating TemplateConfig";

    public static final String TEMPLATE_ID_REQUIRED = "Id is required";
    public static final String TEMPLATE_NOT_FOUND = "No record found for given ID";
    public static final String TEMPLATE_FETCH_SUCCESS = "Data fetched successfully";
    public static final String TEMPLATE_FETCH_ERROR = "Error fetching TemplateConfig";

    public static final String TEMPLATE_FETCH_ALL_SUCCESS = "TemplateConfig fetch success";
    public static final String TEMPLATE_FETCH_ALL_FAILED = "TemplateConfig fetch failed";

    public static final String TEMPLATE_ID_REQUIRED_FOR_UPDATE = "Id is required for update";
    public static final String TEMPLATE_UPDATE_SUCCESS = "Updated successfully";
    public static final String TEMPLATE_UPDATE_ERROR = "Error updating TemplateConfig";

    public static final String TEMPLATE_ID_REQUIRED_FOR_DELETE = "Id is required for delete";
    public static final String TEMPLATE_DELETE_SUCCESS = "TemplateConfig deleted successfully";
    public static final String TEMPLATE_DELETE_NOT_FOUND = "No TemplateConfig found for given ID";
    public static final String TEMPLATE_DELETE_ERROR = "Error deleting TemplateConfig";

    public static final String PREVIEW_FILE_NAME_PDF = "preview.pdf";
    public static final String PREVIEW_FILE_NAME_XLSX = "preview.xlsx";
    public static final String PREVIEW_GENERATION_ERROR = "Error generating preview";

    public static final String CUSTOMFIELDCONFIG_DELETE_SUCCESS = "CustomFieldConfig deleted successfully";
    public static final String CUSTOMFIELDCONFIG_NOT_FOUND = "No CustomFieldConfig found for given ID";
    public static final String CUSTOMFIELDCONFIG_DELETE_FAILED = "Error deleting CustomFieldConfig";

    public static final String REPORT_CONFIG_CREATE_SUCCESS = "Report configuration created successfully";
    public static final String REPORT_CONFIG_CREATE_FAILED = "Error creating report configuration";

    public static final String REPORT_CONFIG_ID_REQUIRED = "Report configuration id is required";
    public static final String REPORT_CONFIG_UPDATE_SUCCESS = "Report configuration updated successfully";
    public static final String REPORT_CONFIG_UPDATE_FAILED = "Error updating report configuration";

    public static final String REPORT_CONFIG_FETCH_SUCCESS = "Report configuration fetched successfully";
    public static final String REPORT_CONFIG_FETCH_FAILED = "Error fetching report configuration";

    public static final String ALL_REPORTSCONFIG_FETCH_FAILED = "Error fetching report configurations";

    public static final String REPORT_CONFIG_DELETE_SUCCESS = "Report configuration deleted successfully";
    public static final String REPORT_CONFIG_NOT_FOUND = "No report configuration found for given id";
    public static final String REPORT_CONFIG_DELETE_FAILED = "Error deleting report configuration";

    public static final String REPORT_FORMATS_FETCH_SUCCESS = "Report Type and formats fetched successfully";
    public static final String REPORT_FORMATS_FETCH_FAILED = "Error fetching report formats";

    public static final String COLLECTION_NAME_REQUIRED = "Collection name is required";
    public static final String MANUAL_SYNC_TRIGGERED_SUCCESS = "Manual sync triggered successfully";
    public static final String MANUAL_SYNC_FAILED = "Error triggering manual sync";

    public static final String ALL_REPORTS_FETCH_FAILED = "Error fetching reports";
    public static final String INDEX_NAME_REQUIRED = "Index name is required";
    public static final String INVALID_INDEX_NAME = "Invalid index name";

    public static final String CUSTOM_FIELD_CONFIG_REQUEST_INVALID = "Custom field configuration request is invalid";
    public static final String CUSTOM_FIELD_CONFIG_ID_REQUIRED = "Custom field configuration id is required";
    public static final String CUSTOMFIELDCONFIG_FETCH_SUCCESS = "Custom field configuration fetched successfully";

    public static final String NO_CUSTOMFIELDCONFIGS_FOUND = "No custom field configurations found";
    public static final String CUSTOM_FIELD_CONFIG_UPDATE_REQUEST_INVALID = "Custom field configuration update request is invalid";

    public static final String SOURCE_COLLECTIONS_FETCH_SUCCESS = "Source collections fetched successfully";
    public static final String ERROR_FETCHING_SOURCE_COLLECTIONS = "Error fetching source collections";

    public static final String COLLECTION_NAME_IS_REQUIRED = "Collection name is required";
    public static final String FIELDS_FETCH_SUCCESS = "Fields fetched successfully";
    public static final String NO_FIELDS_FOUND_FOR_PRODUCT_COLLECTION = "No field configuration found for given product and collection";
    public static final String ERROR_FETCHING_FIELDS = "Error fetching fields";

//	public static final String TEMPLATE_HISTORY_SAVE_FAILED = "Failed to store template history";

    public static final String NO_EXISTING_TEMPLATE_FOUND = "Existing Template Not Found";

    public static final String DATA_FETCH_SUCCESS = "Data Fetched Successfully";
    public static final String FILE_NAME_REQUIRED = "Filename is required";
    public static final String MANUAL_SYNC_ALREADY_RUNNING = "Manual Sync Already Running";
    public static final String REPORT_CODE_REQUIRED = "Report Code is required";
    public static final String INVALID_VERSION = "Invalid Version";
    public static final String REPORT_ROLLBACK_SUCCESS = "Report Rollback is successful";
    public static final String REPORT_DELETE_SUCCESS = "Report Deleted Successfully";
    public static final String VERSION_REQUIRED = "Version is Required";
    public static final String TEMPLATE_ROLLBACK_SUCCESS = "Template Rollback Successful";

    // Request keys
    public static final String PRODUCT_NAME_KEY = "productName";
    public static final String COLLECTION_NAME_KEY = "collectionName";

    // Response keys
    public static final String COLLECTIONS = "collections";
    public static final String COLLECTIONAME = "collectionName";

    // Index names
    public static final String INDEX_REPORTS_METADATA = "reportsmetadata";
    public static final String INDEX_SYSTEM_CONFIG = "systemconfig";
    public static final String INDEX_REPORT_CONFIG = "reportconfig";
    public static final String INDEX_CUSTOM_FIELD_CONFIG = "reportcustomfieldconfig";
    public static final String INDEX_TEMPLATE_CONFIG = "templateconfig";
    public static final String INDEX_AUDITLOG_CONFIG = "auditlog";
    public static final String INDEX_MERCHANT_DEATILS = "merchantdetails";
    public static final String UNSUPPORTED_INDEX = "unsupportedconfig";

    // CORS
    public static final String CORS_ALL = "*";

    // Request param keys
    public static final String PARAM_FILE = "file";
    public static final String PARAM_FILE_NAME = "fileName";
    public static final String SYNC_TRIGGERED = "SYNC_TRIGGERED";

    // Messages / literals
    public static final String UPLOADING_FILE_MSG = "Uploading file";
    public static final String CONTENT_DISPOSITION_PREFIX = "attachment; filename=\"";

    // Pagination defaults
    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 200;

    public static final String DRAFT_AUTOSAVED_SUCCESS = "Draft autosaved successfully";

    public static final String AES_PRETOKEN_SUCCESS = "AES pre-token generated successfully";
    public static final String INVALID_AES_REQUEST = "Invalid AES request";
    public static final String AES_SERVICE_UNAVAILABLE = "AES service temporarily unavailable";
    public static final String AES_PRETOKEN_FAILED = "Failed to generate AES pre-token";
    public static final String AES_UNEXPECTED_ERROR = "Unexpected system error";

    public static final String NO_REPORT_COUNT_TODAY = "No report count data found for today";
    public static final String STATS_REQUEST_NULL = "Stats request cannot be null";
    public static final String NO_ACTIVE_PRODUCTS_TODAY = "No active products found for today";
    public static final String DB_ERROR_ACTIVE_PRODUCTS = "Database error while fetching active products";
    public static final String NO_DELIVERY_CHANNEL_DATA = "No delivery channel performance data found";
    public static final String NO_ANALYTICS_DATA = "No analytics data found";

    // Provider types (for validateStorageAndMailConnection switch)
    public static final String PROVIDER_SFTP = "SFTP";
    public static final String PROVIDER_CLOUD = "CLOUD";
    public static final String PROVIDER_MAILGUN = "MAILGUN";
    public static final String PROVIDER_SMTP = "SMTP";

    // Report format literals
    public static final String REPORT_FORMAT_PDF = "PDF";

    // Content-Disposition prefixes
    public static final String INLINE_CONTENT_DISPOSITION_PREFIX = "inline; filename=\"";
    // Path variable keys
    public static final String PATH_TEMPLATE_ID = "templateId";
    public static final String PATH_VERSION = "version";

    // Scheduler
    public static final String CRON_EVERY_MINUTE = "0 */1 * * * *";
    public static final String ZONE_ASIA_KOLKATA = "Asia/Kolkata";

    public static final String ZONE_UTC = "UTC";


    // Execution type
    public static final String EXECUTION_TYPE_MANUAL = "MANUAL";
    public static final String EXECUTION_TYPE_SCHEDULER = "SCHEDULER";

    // Messages
    public static final String FILE_NOT_FOUND_IN_STORAGE = "File not found in storage";
    public static final String SPEC_NOT_FOUND = "Spec not found";
    public static final String CONFIG_MISSING = "Config missing";
    public static final String SYSTEM_CONFIG_NOT_FOUND_MSG = "System configuration not found";
    public static final String CONTENT_DISPOSITION_ATTACHMENT_PREFIX = "attachment; filename=";
    // Preview filename parts
    public static final String PREVIEW_SUFFIX = "_PREVIEW_";
    public static final int PREVIEW_LIMIT = 50;


    // Rollback validation/messages
    public static final String PRODUCT_NAME_REQUIRED_MSG = "Product name is required";
    public static final String VERSION_POSITIVE_MSG = "Version must be a positive number";
    public static final String SYSTEM_CONFIG_ROLLBACK_SUCCESS = "System configuration rolled back successfully";
    public static final String SYSTEM_CONFIG_ROLLBACK_FAILED = "Failed to rollback system configuration";
    public static final String SYSTEM_CONFIG_RELOAD_CUSTOMFIELDS = "Reloaded customFields Collections successfully";

    // Execution step / tracker messages
    public static final String REQUEST_VALIDATED_MSG = "Request validated";
    public static final String REPORT_SPEC_LOADED_MSG = "Report spec loaded";
    public static final String SYSTEM_CONFIG_LOADED_MSG = "System config loaded";
    public static final String MONGO_DATA_FETCHED_MSG = "Mongo data fetched";
    public static final String FILE_NAME_GENERATED_MSG = "File name generated";
    public static final String REPORT_GENERATED_MSG = "Report generated";
    public static final String METADATA_CREATED_MSG = "Metadata created";
    public static final String DELIVERY_COMPLETED_MSG = "Delivery completed";
    public static final String EXEC_STATS_UPDATED_MSG = "Execution stats updated";
    public static final String RESPONSE_SENT_MSG = "Response sent";

    // Preview related
    public static final String PREVIEW_GENERATION_FAILED_MSG = "Preview generation failed";

    // Request / validation messages used in triggerReport()
    public static final String REQUEST_BODY_NULL_MSG = "Request body is null";
    public static final String INVALID_REQUEST_MSG = "Invalid request";

    // Spec & config loading messages
    public static final String REPORT_SPEC_NOT_FOUND_MSG = "ReportSpec not found";
    public static final String ERR_REPORT_COLUMNS_REQUIRED = "Report output columns are required to fetch data";
    public static final String SPEC_NOT_FOUND_MSG = "Spec not found";
    public static final String SYSTEM_CONFIG_MISSING_MSG = "System config missing";
    public static final String CONFIG_MISSING_MSG = "Config missing";

    // No data case
    public static final String NO_RECORD_FOUND_MSG = "No records found";

    // Manual trigger failure (used as *_MSG variant)
    public static final String MANUAL_TRIGGER_FAILED_MSG = "Manual trigger failed";

    /*
     * =============================== LOG MESSAGES ===============================
     */
    public static final String LOG_FETCH_ALL_START = "Fetching all entities of type: {}";

    public static final String LOG_FETCH_ALL_COUNT = "Fetched {} records";

    public static final String LOG_DB_DELAY_SIMULATION = "Simulating delay before DB access... You have 60 seconds to stop MongoDB.....";

    public static final String LOG_DB_DELAY_WITH_ENTITY = "Simulating delay before DB access... You have 60 seconds to stop MongoDB.....{}";

    public static final String LOG_DB_CONNECTION_FAILED = "Database connection failed: {}";

    public static final String LOG_MONGO_EXCEPTION = "MongoDB exception occurred: {}";

    public static final String LOG_MONGO_SPECIFIC_ERROR = "MongoDB-specific error: {}";

    public static final String LOG_GENERAL_DB_ERROR = "General database error during find operation: {}";

    public static final String LOG_CLEAR_CACHE = "Cleared Redis cache for: {}";

    /*
     * ============ EXCEPTION MESSAGES ===============================
     */
    public static final String ERR_DB_UNAVAILABLE = "Database is currently unavailable. Contact administration.";

    public static final String ERR_MONGO_SAVE_FAILED = "A MongoDB error occurred while saving the record.";

    public static final String ERR_DB_ACCESS_FAILED = "An unexpected error occurred while accessing the database.";

    public static final String ERR_FIND_OPERATION_FAILED = "MongoDB error occurred during find operation.";

    public static final String ERR_FIND_UNEXPECTED = "Unexpected database error occurred while retrieving the record.";

    public static final String ERR_UPDATE_FAILED = "Error updating entity";

    public static final String ERR_UPDATE_QUERY_FAILED = "Error updating entity with query";

    public static final String ERR_DELETE_FAILED = "Error deleting entity";

    /*
     * =============================== VALIDATION ===============================
     */
    public static final String ERR_QUERY_MUST_NOT_BE_NULL = "Query must not be null";

    /*
     * =============================== CACHE ===============================
     */
    public static final String CACHE_SUFFIX = "Cache";

    /*
     * ======= DATABASE – COMMON ========
     */

    public static final String ERR_UNEXPECTED_DB_ERROR = "Unexpected database error occurred while retrieving the record.";

    /*
     * ======DATABASE – MONGO OPERATIONS ============
     */
    public static final String ERR_MONGO_CREATE_FAILED = "MongoDB error occurred during create operation.";

    public static final String ERR_MONGO_FIND_FAILED = "MongoDB error occurred during find operation.";

    public static final String ERR_MONGO_UPDATE_FAILED = "MongoDB error occurred during update operation.";

    /*
     * =========== SYSTEM CONFIGURATION =============
     */
    public static final String ERR_SYSTEM_CONFIG_FETCH_FAILED = "Failed to fetch SystemConfiguration for product: ";

    public static final String LOG_SYSTEM_CONFIG_FETCH_FAILED = "Error fetching SystemConfiguration for product '{}': {}";

    /*
     * =============================== FIELD NAMES ===============================
     */
    public static final String FIELD_PRODUCT_NAME = "productName";

    /*
     * =============================== REQUEST / JSON / HEADER ERRORS
     * ===============================
     */
    public static final String ERR_INVALID_REQUEST_PAYLOAD = "Invalid request payload";

    public static final String ERR_UNSUPPORTED_CONTENT_TYPE = "Unsupported Content-Type";

    public static final String ERR_RESPONSE_FORMAT_NOT_SUPPORTED = "Requested response format is not supported";

    /*
     * ============== VALIDATION ERRORS ===============================
     */
    public static final String ERR_VALIDATION_FAILED = "Validation failed";

    /*
     * ============ DATABASE ERRORS ===============================
     */
    public static final String ERR_DATABASE_CONSTRAINT_VIOLATION = "Database constraint violation";

    public static final String ERR_DATABASE_OPERATION_FAILED = "Database operation failed";

    /*
     * ============ SECURITY ERRORS ===============================
     */
    public static final String ERR_UNAUTHORIZED = "Unauthorized";

    public static final String ERR_ACCESS_DENIED = "Access denied";

    /*
     * ============SYSTEM / SERVICE ERRORS ===============================
     */
    public static final String ERR_INTERNAL_SERVER_ERROR = "Internal Server Error";

    public static final String ERR_SERVICE_OPERATION_FAILED = "Service operation failed";

    /*
     * ============== TEMPLATE / REPORT ERRORS ===============================
     */
    public static final String TEMPLATE_HISTORY_SAVE_FAILED = "Failed to save template history";

    public static final String ERR_TEMPLATE_CONFIG_CREATE_FAILED = "Failed to create template configuration";

    /*
     * ===============FILE / DOCUMENT ERRORS ===============================
     */
    public static final String ERR_PDF_GENERATION_FAILED = "Failed to generate PDF document";

    public static final String ERR_XLSX_GENERATION_FAILED = "XLSX generation failed";

    /*
     * ============= EXTERNAL SYSTEM ERRORS ===============================
     */
    public static final String ERR_EXTERNAL_SYSTEM_FAILURE = "External system failure";

    /*
     * ==============ENCRYPTION / SECURITY ERRORS ===============
     */
    public static final String ERR_INVALID_ENCRYPTED_PAYLOAD = "INVALID_ENCRYPTED_PAYLOAD";

    public static final String ERR_RESPONSE_ENCRYPTION_FAILED = "RESPONSE_ENCRYPTION_FAILED";

    public static final String ERR_INVALID_ENCRYPTED_DATA = "Invalid encrypted data";

    /*
     * ===========SYSTEM CONFIGURATION ERRORS =================
     */
    public static final String ERR_SYSTEM_CONFIGURATION_ALREADY_DELETED = "SYSTEM_CONFIGURATION_ALREADY_DELETED";

    public static final String ERR_SYSTEM_CONFIGURATION_DELETE_FAILED = "SYSTEM_CONFIGURATION_DELETE_FAILED";

    public static final String ERR_SYSTEM_CONFIGURATION_DELETE_MESSAGE = "Unable to delete system configuration at this time";

    public static final String ERR_SYSTEM_CONFIGURATION_ROLLBACK_FAILED = "Rollback failed";

    /*
     * ========== PROVIDER ERRORS ===========
     */
    public static final String ERR_UNSUPPORTED_PROVIDER = "UNSUPPORTED_PROVIDER";

    public static final String ERR_PROVIDER_MAPPING_FAILED = "PROVIDER_MAPPING_FAILED";

    /*
     * ==========STORAGE / MAIL ERRORS ===========
     */
    public static final String ERR_MAIL_SEND_FAILED = "Failed to send email notification";

    public static final String ERR_SFTP_DOWNLOAD_FAILED = "Failed to download file from SFTP";

    /*
     * =============================== CRYPTO ERRORS ===============================
     */
    public static final String ERR_CRYPTO_OPERATION_FAILED = "Crypto operation failed";

    /*
     * =============================== LOG MESSAGES ===============================
     */
    public static final String LOG_BAD_REQUEST = "Bad request: {}";

    public static final String LOG_DATABASE_CONSTRAINT = "Database constraint violation";

    public static final String LOG_DATABASE_ERROR = "Database error";

    public static final String LOG_AUTHENTICATION_FAILED = "Authentication failed";

    public static final String LOG_ACCESS_DENIED = "Access denied";

    public static final String LOG_CLIENT_ABORTED = "Client aborted connection";

    public static final String LOG_ASYNC_ABORTED = "Async request aborted";

    public static final String LOG_STREAM_DISCONNECTED = "Client disconnected during streaming";

    public static final String LOG_UNHANDLED_EXCEPTION = "Unhandled exception";

    public static final String LOG_PDF_RENDERING_FAILED = "PDF rendering failed";

    public static final String LOG_EXTERNAL_SYSTEM_FAILURE = "External system failure";

    public static final String LOG_TEMPLATE_CONFIG_CREATE_FAILED = "Template configuration creation failed";

    public static final String LOG_XLSX_GENERATION_FAILED = "XLSX generation failed";

    public static final String LOG_MAIL_SEND_FAILED = "Mail send failed";

    public static final String LOG_SFTP_DOWNLOAD_FAILED = "SFTP download failed";

    public static final String LOG_CRYPTO_OPERATION_FAILED = "Crypto operation failed";

    public static final String LOG_DATA_NOT_FOUND = "Data not found: {}";

    /*
     * =========== CUSTOM FIELD CONFIG ===============================
     */
    public static final String ERR_CUSTOM_FIELD_COMPARE_FAILED = "Failed to compare custom field config data";

    /*
     * ======== DATE / TIME FORMATS ===============================
     */
    public static final String DATE_TIME_FORMAT_DD_MM_YYYY = "dd/MM/yyyy hh:mm:ss a";

    /*
     * =========== REPORT SPEC / CONFIG ===============================
     */
    public static final String ERR_REPORT_SPEC_DEEP_COPY_FAILED = "Failed to deep copy ReportSpec";

    public static final String ERR_REPORT_HISTORY_SERIALIZATION_FAILED = "Failed to serialize report spec for history";

    public static final String ERR_REPORT_HISTORY_SAVE_FAILED = "Failed to save report history";

    public static final String ERR_REPORT_CONFIG_NOT_FOUND = "Report configuration not found for product: ";

    /*
     * ======== REPORT CODE GENERATION ===============================
     */
    public static final String REGEX_NON_ALPHANUMERIC = "[^A-Z0-9]";

    public static final String REGEX_MULTIPLE_UNDERSCORES = "_+";

    public static final String UNDERSCORE = "_";

    /*
     * =============================== QUERY FIELDS ===============================
     */
    public static final String FIELD_REPORT_CODE = "reportSpecifications.reportCode";
    public static final String FIELD_REPORT_CODE_SIMPLE = "reportCode";

    public static final String FIELD_VERSION = "version";

    /*
     * =============================== QUERY FIELDS ===============================
     */
    public static final String FIELD_REPORT_SPEC_CODE = "reportSpecifications.reportCode";

    /*
     * =============================== TEMP STORAGE / ENCRYPTION
     * ===============================
     */
    public static final String FIELD_ID = "_id";

    public static final String FIELD_AES_KEY = "aes.key";

    public static final String ERR_ENCRYPTION_KEY_EXPIRED = "Encryption key expired or invalid";

    public static final String ERR_AES_KEY_NOT_FOUND = "AES key not found in TempStorage";

    public static final String ERR_AES_KEY_REQUIRED_ENCRYPT = "AES key is required for encryption";

    public static final String ERR_AES_KEY_REQUIRED_DECRYPT = "AES key is required for decryption";

    /*
     * =============================== CONFIG COMPARISON
     * ===============================
     */
    public static final String LOG_CONFIG_CHANGED = "Config change detected → field='{}', old='{}', new='{}'";

    public static final String LOG_NO_CONFIG_CHANGES = "No meaningful configuration changes detected.";

    public static final String ERR_CONFIG_COMPARE_FAILED = "Failed to compare system configuration JSON";

    /*
     * =============================== STORAGE VALIDATION
     * ===============================
     */
    public static final String ERR_SFTP_INFO_NULL = "SFTP info cannot be null";

    public static final String ERR_SFTP_CONFIG_INVALID = "Missing or invalid SFTP configuration";

    public static final String ERR_SFTP_CONNECT_FAILED = "Unable to connect to SFTP server";

    public static final String ERR_SFTP_DIR_ACCESS_FAILED = "Unable to access remote directory on SFTP";

    /*
     * =============================== CLOUD VALIDATION
     * ===============================
     */
    public static final String ERR_CLOUD_INFO_NULL = "Cloud storage info cannot be null";

    public static final String ERR_CLOUD_PROVIDER_REQUIRED = "Cloud vendor provider must be specified";

    public static final String ERR_UNSUPPORTED_CLOUD_PROVIDER = "Cloud vendor not supported yet: ";

    public static final String ERR_AWS_S3_MISSING_FIELDS = "Missing required AWS S3 configuration fields";

    public static final String ERR_AWS_S3_ACCESS_DENIED = "Access denied to S3 bucket. Please verify IAM permissions.";

    public static final String ERR_AWS_S3_BUCKET_NOT_FOUND = "S3 bucket does not exist.";

    public static final String ERR_AWS_S3_VALIDATION_FAILED = "AWS S3 validation failed";

    /*
     * =============================== SMTP / MAIL ===============================
     */
    public static final String ERR_SMTP_CONFIG_NULL = "smtp mailConfig cannot be null";

    public static final String ERR_SMTP_CONFIG_INVALID = "Missing or invalid SMTP configuration fields";

    public static final String ERR_SMTP_AUTH_FAILED = "SMTP authentication failed. Please verify username/password.";

    public static final String ERR_SMTP_CONNECT_FAILED = "Failed to connect to SMTP server";

    /*
     * =============================== MAILGUN ===============================
     */
    public static final String ERR_MAILGUN_CONFIG_NULL = "mailConfig cannot be null";

    public static final String ERR_MAILGUN_CONFIG_INVALID = "Missing required Mailgun configuration fields";

    public static final String ERR_MAILGUN_CONNECT_FAILED = "Failed to connect to Mailgun API";

    public static final String ERR_MAILGUN_HTTP_FAILED = "Mailgun validation failed with HTTP status: ";

    /*
     * =============================== SFTP / SSH CONFIG
     * ===============================
     */
    public static final String SSH_STRICT_HOST_KEY_CHECKING = "StrictHostKeyChecking";

    public static final String SSH_STRICT_HOST_KEY_NO = "no";

    public static final String SFTP_CHANNEL = "sftp";

    public static final int SFTP_CONNECTION_TIMEOUT_MS = 5000;
    public static final String ERR_AWS_S3_VALIDATION_UNEXPECTED = "AWS S3 validation failed due to unexpected error";

    /*
     * =============================== SMTP PROPERTIES
     * ===============================
     */
    public static final String SMTP_HOST = "mail.smtp.host";

    public static final String SMTP_PORT = "mail.smtp.port";

    public static final String SMTP_AUTH = "mail.smtp.auth";

    public static final String SMTP_STARTTLS_ENABLE = "mail.smtp.starttls.enable";

    public static final String SMTP_SSL_ENABLE = "mail.smtp.ssl.enable";

    public static final String SMTP_CONNECTION_TIMEOUT = "mail.smtp.connectiontimeout";

    public static final String SMTP_TIMEOUT = "mail.smtp.timeout";

    public static final String SMTP_WRITE_TIMEOUT = "mail.smtp.writetimeout";

    /*
     * =============TIMEOUT VALUES (ms) ===============================
     */
    public static final String SMTP_TIMEOUT_MS = "5000";
    public static final String SMTP_TEST_SUBJECT = "SMTP Connection Test";

    public static final String SMTP_TEST_SUCCESS_MESSAGE = "SMTP configuration verified successfully.";

    public static final String MAIL_VALIDATION_SUCCESS = "Mail validation successful";

    public static final String RESPONSE_CONNECTION_ACTIVE = "connectionActive";

    /*
     * =============================== MAILGUN – HTTP / AUTH
     * ===============================
     */
    public static final String MAILGUN_AUTH_PREFIX = "api:";

    public static final String HTTP_AUTHORIZATION = "Authorization";

    public static final String HTTP_BASIC_PREFIX = "Basic ";

    public static final String HTTP_CONTENT_TYPE = "Content-Type";

    public static final String CONTENT_TYPE_FORM_URLENCODED = "application/x-www-form-urlencoded";

    public static final String HTTP_METHOD_POST = "POST";

    /*
     * =============================== MAILGUN – TIMEOUTS (ms)
     * ===============================
     */
    public static final int MAILGUN_TIMEOUT_MS = 5000;

    /*
     * =============================== MAILGUN – REQUEST BODY
     * ===============================
     */
    public static final String MAILGUN_PARAM_FROM = "from=";

    public static final String MAILGUN_PARAM_TO = "&to=";

    public static final String MAILGUN_PARAM_SUBJECT = "&subject=";

    public static final String MAILGUN_PARAM_TEXT = "&text=";

    public static final String MAILGUN_TEST_SUBJECT = "Mailgun Connection Test";

    public static final String MAILGUN_TEST_SUCCESS_TEXT = "Mailgun configuration verified successfully.";

    /*
     * ============= MAILGUN – RESPONSE ===============================
     */
    public static final String MAILGUN_VALIDATION_SUCCESS = "Mailgun validation successful";

    public static final String MAILGUN_VALIDATION_FAILED_STATUS = "Mailgun validation failed with HTTP status: ";

    public static final String ERR_SYS_CONFIG_HISTORY_SERIALIZATION_FAILED = "Failed to serialize system configuration for history";

    public static final String ERR_SYS_CONFIG_HISTORY_SAVE_FAILED = "Failed to save system config history";

    /*
     * ========== TEMPLATE CONFIG ===============================
     */
    public static final String TEMPLATE_CODE_SEPARATOR = "_";

    public static final String TEMPLATE_CODE_SANITIZE_REGEX = "[^A-Z0-9]";

    public static final String TEMPLATE_CODE_MULTIPLE_UNDERSCORE_REGEX = "_+";

    public static final int TEMPLATE_CODE_SUFFIX_LENGTH = 6;

    /*
     * =============== TEMPLATE HISTORY ===============================
     */
    public static final String ERR_TEMPLATE_HISTORY_SERIALIZATION_FAILED = "Failed to serialize template snapshot for history storage";

    public static final String ERR_TEMPLATE_HISTORY_SAVE_FAILED = "Failed to store template history";

    public static final String FIELD_IS_DELETED = "isDeleted";

    public static final String FIELD_IS_LATEST = "isLatest";

    // 🔹 Access-control field names (report access scoping, also used to build ES access filters)
    public static final String FIELD_VISIBLE_TO_ALL = "visibleToAll";

    public static final String FIELD_ALLOWED_USER_GROUPS = "allowedUserGroups";

    public static final String FIELD_ALLOWED_USERS = "allowedUsers";

    public static final String FIELD_ALLOWED_DEPARTMENTS = "allowedDepartments";

    public static final String FIELD_ALLOWED_ROLES = "allowedRoles";

    public static final String FIELD_ACTIVE ="active";

    public static final String ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND = "No CustomFieldConfig records found";

    public static final String ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND_BY_ID = "CustomFieldConfig not found for id: ";

    public static final String ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND_FOR_PRODUCT = "No config found for product";

    public static final String ERR_CUSTOM_FIELD_CONFIG_UPDATE_FAILED = "Failed to update custom field config for product: ";

    public static final String ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND_OR_DELETED = "CustomFieldConfig not found or already deleted: ";

    public static final String ERR_CUSTOM_FIELD_CONFIG_DELETE_FAILED = "Failed to delete custom field mapping";

    public static final String ERR_CUSTOM_FIELDS_NOT_FOUND_FOR_PRODUCT_AND_COLLECTION = "No fields found for product: ";

    public static final String ERR_CUSTOM_FIELDS_NOT_FOUND_FOR_COLLECTIONS = "and collection: ";















    public static final String COLON_SPACE = ": ";
    public static final String ASTERISK = "*";
    public static final String MONGO_POOL_KEY_PREFIX = "MONGO|";
    public static final String SSL_FINGERPRINT_NONE = "NO_SSL";
    public static final String URI_PARAM_TLS_TRUE = "tls=true";
    public static final String URI_PARAM_SSL_TRUE = "ssl=true";
    public static final String URI_PARAM_TLS_ALLOW_INVALID_HOSTNAMES = "tlsAllowInvalidHostnames";
    public static final String URI_PARAM_SSL_INVALID_HOSTNAME_ALLOWED = "sslInvalidHostNameAllowed";
    public static final String MONGO_COMMAND_PING = "ping";
    public static final String KEY_DATABASE = "database";
    public static final String KEY_ERROR = "error";
    public static final String MARGIN_LEFT_KEY = "left";
    public static final String MARGIN_RIGHT_KEY = "right";
    public static final String MARGIN_TOP_KEY = "top";
    public static final String MARGIN_BOTTOM_KEY = "bottom";
    public static final String FIELD_DESCRIPTION = "description";
    public static final String ELLIPSIS = "...";
    public static final String DOT_DOT = "..";
    public static final String PROP_INTERNAL_ALLOWED_PATHS = "${file.internal.allowed.paths:}";
    public static final String PROP_FILE_UPLOAD_DIR = "${file.upload-dir:uploads}";
    public static final String FORMAT_TPS_TWO_DECIMALS = "%.2f";
    public static final String CONTEXT_REPORT_CODE = "reportCode";
    public static final String CONTEXT_REPORT_VERSION = "reportVersion";
    public static final String CONTEXT_FILTERS = "filters";
    public static final String SERVICE_MAILGUN_EMAIL = "mailgunEmailService";
    public static final String SERVICE_SMTP_EMAIL = "smtpEmailService";
    public static final String S3_SCHEME_PREFIX = "s3://";
    public static final String S3_STREAMING_UPLOAD_FAILED = "S3 streaming upload failed";
    public static final String REGEX_MULTIPLE_SLASHES = "/{2,}";
    public static final String FALLBACK_DELIVERY_METHOD = "deliveryFallback";
    public static final String PROP_REPORTS_ENCRYPTION_KEY = "${reports.encryption.key}";
    public static final String PROP_REPORTS_AES_ENCRYPTION_KEY = "${reports.aes.encryption.key}";
    public static final String AES_GCM_NO_PADDING = "AES/GCM/NoPadding";
    public static final String PBKDF2_WITH_HMAC_SHA256 = "PBKDF2WithHmacSHA256";
    public static final String CSV_EOL_LF = "\n";
    public static final String CSV_EOL_CRLF = "\r\n";
    public static final String CSV_SERIAL_HEADER = "S.NO";
    public static final String CSV_SERIAL_HEADER_TITLE = "S.No";
    public static final String CSV_HEADER_NETWORK = "Network";
    public static final String CSV_HEADER_NETWORK_UPPER = "NETWORK";
    public static final String CSV_HEADER_DEVICE_CHANNEL = "DEVICE CHANNEL";
    public static final String CSV_HEADER_ACQUIRING_TYPE = "ACQUIRING TYPE";
    public static final String CSV_HEADER_SETTLEMENT_TYPE = "SETTLEMENT TYPE";
    public static final String CSV_HEADER_TRANSACTION_TYPE = "TRANSACTION TYPE";
    public static final String CSV_HEADER_APPROVED_COUNT = "APPROVED COUNT";
    public static final String CSV_HEADER_APPROVED_AMOUNT = "APPROVED AMOUNT";
    public static final String CSV_HEADER_FAILED_COUNT = "FAILED COUNT";
    public static final String CSV_HEADER_FAILED_AMOUNT = "FAILED AMOUNT";
    public static final String CSV_HEADER_TOTAL_COUNT = "TOTAL COUNT";
    public static final String CSV_HEADER_TOTAL_AMOUNT = "TOTAL AMOUNT";
    public static final String CSV_LABEL_TOTAL = "Total";
    public static final String CSV_LABEL_COUNT_SUFFIX = " Count";
    public static final String CSV_LABEL_AMOUNT_SUFFIX = " Amount";
    public static final String FIELD_SCHEME = "scheme";
    public static final String REGEX_HEX_COLOR = "#([0-9a-fA-F]{6})";
    public static final String FONT_NAME_COURIER = "COURIER";
    public static final String FONT_NAME_HELVETICA = "HELVETICA";
    public static final String FONT_NAME_TIMES_ROMAN = "TIMES_ROMAN";
    public static final String FONT_NAME_SYMBOL = "SYMBOL";
    public static final String FONT_NAME_ZAPFDINGBATS = "ZAPFDINGBATS";
    public static final String BORDER_STYLE_NONE = "NONE";
    public static final String BORDER_STYLE_SOLID = "SOLID";
    public static final String BORDER_STYLE_DOTTED = "DOTTED";
    public static final String BORDER_STYLE_DASHED = "DASHED";
    public static final String BORDER_STYLE_DOUBLE = "DOUBLE";
    public static final String BORDER_STYLE_GROOVE = "GROOVE";
    public static final String BORDER_STYLE_RIDGE = "RIDGE";
    public static final String BORDER_STYLE_INSET = "INSET";
    public static final String BORDER_STYLE_OUTSET = "OUTSET";
    public static final String PAGE_SIZE_LETTER = "LETTER";
    public static final String PAGE_SIZE_LEGAL = "LEGAL";
    public static final String PAGE_SIZE_A0 = "A0";
    public static final String PAGE_SIZE_A1 = "A1";
    public static final String PAGE_SIZE_A2 = "A2";
    public static final String PAGE_SIZE_A3 = "A3";
    public static final String PAGE_SIZE_A4 = "A4";
    public static final String PAGE_SIZE_A5 = "A5";
    public static final String PAGE_SIZE_A6 = "A6";
    public static final String PAGE_SIZE_B0 = "B0";
    public static final String PAGE_SIZE_B1 = "B1";
    public static final String PAGE_SIZE_B2 = "B2";
    public static final String PAGE_SIZE_B3 = "B3";
    public static final String PAGE_SIZE_B4 = "B4";
    public static final String PAGE_SIZE_B5 = "B5";
    public static final String PAGE_SIZE_TABLOID = "TABLOID";
    public static final String PAGE_SIZE_LEDGER = "LEDGER";
    public static final String TXN_TYPE_AUTH = "AUTH";
    public static final String TXN_TYPE_INCREMENTAL_PREAUTH = "INCREMENTAL_PREAUTH";
    public static final String TXN_TYPE_PREAUTH_COMPLETION = "PREAUTHCOMPLETION";
    public static final String TXN_TYPE_REFUND = "REFUND";
    public static final String TXN_TYPE_REVERSAL = "REVERSAL";
    public static final String TXN_TYPE_REVERSAL_TIMED_OUT = "REVERSAL_TIMED_OUT";
    public static final String TXN_TYPE_PREAUTH = "PREAUTH";
    public static final String TXN_TYPE_PREAUTH_CANCELLATION = "PREAUTHCANCELLATION";
    public static final String TXN_LABEL_PURCHASE = "PURCHASE";
    public static final String TXN_LABEL_INCREMENTAL_PREAUTH = "INCREMENTAL PREAUTH";
    public static final String TXN_LABEL_PREAUTH_COMPLETION = "PREAUTH COMPLETION";
    public static final String TXN_LABEL_REFUND = "REFUND";
    public static final String TXN_LABEL_REVERSAL = "REVERSAL";
    public static final String TXN_LABEL_REVERSAL_TIMEDOUT = "REVERSAL TIMEDOUT";
    public static final String TXN_LABEL_PREAUTH = "PREAUTH";
    public static final String TXN_LABEL_PREAUTH_CANCELLATION = "PREAUTH CANCELLATION";
    public static final String FILTER_CONDITION_OR = "OR";
    public static final String FILTER_OPERATOR_EQ = "EQ";
    public static final String FILTER_OPERATOR_NE = "NE";
    public static final String FILTER_OPERATOR_LIKE = "LIKE";
    public static final String FILTER_OPERATOR_STARTS_WITH = "STARTS_WITH";
    public static final String FILTER_OPERATOR_ENDS_WITH = "ENDS_WITH";
    public static final String FILTER_OPERATOR_IN = "IN";
    public static final String FILTER_OPERATOR_NOT_IN = "NOT_IN";
    public static final String FILTER_OPERATOR_IS_NULL = "IS_NULL";
    public static final String FILTER_OPERATOR_IS_NOT_NULL = "IS_NOT_NULL";
    public static final String FILTER_OPERATOR_GT = "GT";
    public static final String FILTER_OPERATOR_GTE = "GTE";
    public static final String FILTER_OPERATOR_LT = "LT";
    public static final String FILTER_OPERATOR_LTE = "LTE";
    public static final String FILTER_TYPE_STRING = "STRING";
    public static final String FILTER_TYPE_INTEGER = "INTEGER";
    public static final String FILTER_TYPE_DECIMAL = "DECIMAL";
    public static final String FILTER_TYPE_BOOLEAN = "BOOLEAN";
    public static final String FILTER_TYPE_DATE = "DATE";
    public static final String FILTER_TYPE_TIME = "TIME";
    public static final String FILTER_TYPE_DATETIME = "DATETIME";
    public static final String REGEX_CASE_INSENSITIVE = "i";
    public static final String REGEX_START = "^";
    public static final String REGEX_END = "$";
    public static final String COMMA = ",";
    public static final String MONGO_EXPR_PREFIX = "$";
    public static final String MONGO_EXPR_EQ = "$eq";
    public static final String MONGO_EXPR_NE = "$ne";
    public static final String MONGO_EXPR_GT = "$gt";
    public static final String MONGO_EXPR_GTE = "$gte";
    public static final String MONGO_EXPR_LT = "$lt";
    public static final String MONGO_EXPR_LTE = "$lte";
    public static final String MONGO_EXPR_TO_DECIMAL = "$toDecimal";

    /*
     * ========COMMON API RESPONSE KEYS ===============================
     */
    public static final String RESPONSE_RECORDS = "records";

    public static final String RESPONSE_TOTAL = "total";

    public static final String RESPONSE_NEXT_SEARCH_AFTER = "nextSearchAfter";

    /*
     * ======== COMMON API MESSAGES / STATUS ===============================
     */
    public static final String MSG_DATA_FETCH_SUCCESS = "Data fetched successfully";

    public static final int HTTP_STATUS_OK = 200;

    /*
     * ============= COMMON API MESSAGES ===============================
     */
    public static final String MSG_REQUEST_BODY_NULL = "Request body must not be null";

    public static final String MSG_INVALID_NESTED_JSON = "Invalid nested search JSON";


    public static final String MSG_NO_DATA_FOUND_FOR_FILTER = "No data found for applied filter";

    public static final String MSG_OPERATION_FAILED = "Operation failed";

    /*
     * ============HTTP STATUS CODES ===============================
     */
    public static final int HTTP_BAD_REQUEST = 400;

    public static final int HTTP_OK = 200;

    public static final int HTTP_INTERNAL_SERVER_ERROR = 500;

    public static final String ERR_JSON_CONVERSION_FAILED = "Unable to convert to JSON";


    public static final String ERR_UNSUPPORTED_FREQUENCY = "Unsupported frequency: ";

    public static final String ERR_FETCH_ALL_RECORDS = "Error fetching all records";




    public static final String ASIA_KOLKATA_ZONE = "Asia/Kolkata";

    // File storage / directory
    public static final String DEFAULT_UPLOAD_DIR = "uploads";
    public static final String UPLOAD_DIR_CREATE_FAILED = "Could not create directory for uploads.";

    // Validation messages
    public static final String REQUEST_OBJECT_NULL = "Request object cannot be null";
    public static final String INVALID_REQUEST_PAYLOAD = "Invalid request payload format";
    public static final String PRODUCT_NAME_MISSING = "Product name is missing in request";
    public static final String INVALID_FILE_PATH = "Invalid file path: ";

    // File storage errors
    public static final String FILE_STORE_FAILED = "Failed to store file on disk: ";
    public static final String METADATA_SAVE_FAILED = "Failed to save file metadata in database for file: ";
    public static final String UNEXPECTED_STORE_ERROR = "Unexpected error while storing file: ";

    // DB / metadata
    public static final String METADATA_FETCH_FAILED = "Failed to fetch file metadata from database for file: ";
    public static final String METADATA_NOT_FOUND = "Report metadata not found for file: ";
    public static final String FILE_NOT_READY = "Uploaded files cannot be downloaded until processing is completed";

    // Load file
    public static final String FILE_NOT_FOUND_ON_STORAGE = "File not found on storage for file: ";
    public static final String INVALID_FILE_PATH_ACCESS = "Invalid file path access attempt: ";
    public static final String FILE_NOT_READABLE = "File not found or not readable: ";
    public static final String INVALID_FILE_PATH_LOADING = "Invalid file path while loading file: ";
    public static final String ACCESS_DENIED_LOADING = "Access denied while loading file: ";
    public static final String UNEXPECTED_LOAD_ERROR = "Unexpected error while loading file: ";

    // Fetch metadata list
    public static final String FETCH_METADATA_FAILED = "Failed to fetch report metadata";
    public static final String UNEXPECTED_FETCH_METADATA_ERROR = "Unexpected error while fetching report metadata";

    // Multipart
    public static final String IO_ERROR_MULTIPART = "IO error while converting file to MultipartFile: ";
    public static final String UNEXPECTED_MULTIPART_ERROR = "Unexpected error while loading file as MultipartFile: ";

    // Mongo fields / channels
    public static final String FIELD_FILE_NAME = "fileName";
    public static final String FIELD_COMM_CHANNEL = "communicationChannel";
    public static final String CHANNEL_CLOUD = "CLOUD";
    public static final String CHANNEL_SFTP = "SFTP";

    // Date formats
    public static final String DATE_FORMAT = "yyyy-MM-dd";
    public static final String TIME_FORMAT = "HH:mm:ss";

    // Media type
    public static final String APPLICATION_OCTET_STREAM = "application/octet-stream";

    // Manual sync / ES messages
    public static final String ERR_UNSUPPORTED_INDEX_SYNC = "Unsupported index for sync: ";
    public static final String ERR_MANUAL_SYNC_FAILED = "Manual sync failed for index: ";
    public static final String ERR_SET_ID_FAILED = "Failed to set ID on ";
    public static final String ERR_MISSING_GET_ID = "Missing getId() method on class: ";
    public static final String ERR_EXTRACT_ID_NULL = "Cannot extract ID from null object";
    public static final String ERR_EXTRACT_ID_FAILED = "Failed to extract ID from model: ";

    // Mongo / document fields not yet in constants
    public static final String FIELD_CREATED_AT = "createdAt";
    public static final String FIELD_LAST_MODIFIED_AT = "lastModifiedAt";
    public static final String FIELD_EXECUTION_START_TIME = "executionStartTime";
    public static final String FIELD_EXECUTION_END_TIME = "executionEndTime";
    public static final String FIELD_REPORT_TYPE = "reportType";
    public static final String FIELD_REPORT_SPECS = "reportSpecifications";
    public static final String FIELD_REPORT_SPEC_OUTPUT_FILE_NAME = "reportSpecifications.outputFileName";

    // Mongo / reflection helpers
    public static final String MONGO_ID_FIELD = "_id";
    public static final String METHOD_SET_ID = "setId";
    public static final String METHOD_GET_ID = "getId";

    // Batch size
    public static final int DEFAULT_BATCH_SIZE = 500;

    // Normalization fields
    public static final String FIELD_TRANSACTION_AMOUNT = "transactionAmount";
    public static final String FIELD_SALES_DATE_TIME = "salesDateTime";
    public static final String FIELD_PORT = "port";
    public static final String FIELD_TRANSACTION_VOLUME = "transactionVolume";
    public static final String FIELD_SALE_DATE = "saleDate";
    public static final String FIELD_TXN_COMPLETE_DATE_TIME = "txnCompleteDateTime";
    public static final String FIELD_PROCESSING_DATE = "processingDate";

    public static final String COLLECTION_SYSTEM_CONFIG = C001SYSTEMCONFIGURATION;
    public static final String COLLECTION_CUSTOM_FIELD_CONFIG = C002CUSTOMFIELDCONFIG;
    public static final String COLLECTION_TEMPLATE_CONFIG = C003TEMPLATECONFIG;
    public static final String COLLECTION_REPORTS_CONFIG = C004REPORTSCONFIGURATION;
    public static final String COLLECTION_REPORTS_METADATA = C005REPORTSMETADATA;
    public static final String COLLECTION_AUDIT_LOG = C011_AUDIT_LOG;

    public static final String MONGO_CLASS_FIELD = "_class";

    public static final String OP_INSERT = "insert";
    public static final String OP_UPDATE = "update";
    public static final String OP_REPLACE = "replace";
    public static final String OP_DELETE = "delete";

    public static final long FALLBACK_THRESHOLD_MILLIS = 5 * 60 * 1000; // 5 minutes

    public static final long BASE_BACKOFF_MILLIS = 1000L;
    public static final long MAX_BACKOFF_MILLIS = 30000L;

    public static final int MAX_RETRY_ATTEMPTS = 3;
    public static final long RETRY_SLEEP_BASE_MILLIS = 500L;

    public static final int CHANGE_STREAM_AWAIT_SECONDS = 30;

    public static final String DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS = "yyyy-MM-dd HH:mm:ss";

    public static final String INDEX_SYSTEMCONFIG = "systemconfig";
    public static final String INDEX_REPORTCUSTOMFIELDCONFIG = "reportcustomfieldconfig";
    public static final String INDEX_TEMPLATECONFIG = "templateconfig";
    public static final String INDEX_REPORTCONFIG = "reportconfig";
    public static final String INDEX_REPORTSMETADATA = "reportsmetadata";

    public static final String FIELD_REPORT_SPECIFICATIONS = "reportSpecifications";
    public static final String ERR_UNSUPPORTED_INDEX = "Unsupported index: ";

    public static final String ERR_NULL_OBJECT_ID = "Object ID cannot be null";

    public static final String ERR_GET_ID_RETURNED_NULL = "getId() returned null for class: ";


    // ---- Retry scheduler configuration ----
    public static final String RETRY_SCHEDULER_INTERVAL_PROP = "${reports.retry.interval-ms:300000}";

    // ---- Retry-related Mongo fields ----
    public static final String FIELD_RETRYABLE = "retryable";
    public static final String FIELD_RETRY_STATUS = "retryStatus";
    public static final String FIELD_ATTEMPT_COUNT = "attemptCount";
    public static final String FIELD_MAX_RETRIES = "maxRetries";

    // ---- Retry failure reasons ----
    public static final String ERR_MISSING_CONFIG_OR_SPEC = "Missing config/spec during retry";

    public static final String EXECUTED_BY_SCHEDULER = "SCHEDULER";

    public static final String ERR_SYSTEM_CONFIG_INACTIVE = "System configuration inactive or missing";

    public static final String ERR_NO_DATA_FROM_MONGO = "No data returned from MongoDB";

    public static final String ERR_AES_KEY_MISSING = "AES key is missing or empty. Report generation aborted.";

    public static final String ERR_EMAIL_RECIPIENTS_EMPTY = "Email recipients are empty";
    // User-facing messages (report execution)
    public static final String USER_MSG_CRON_SKIP = "Report skipped: not scheduled to run at this time.";
    public static final String USER_MSG_CONFIG_MISSING = "Report failed: system configuration is missing or inactive.";
    public static final String USER_MSG_NO_DATA = "Report completed: no data found for the selected period.";
    public static final String USER_MSG_DATA_SOURCE_DOWN = "Report failed: data source is unavailable. Please try again later.";
    public static final String USER_MSG_AES_MISSING = "Report failed: encryption key is not configured.";
    public static final String USER_MSG_GENERATION_ERROR = "Report failed while generating the file. Please contact support if this persists.";
    public static final String USER_MSG_DELIVERY_ERROR = "Report generated but delivery failed. Please retry or contact support.";
    public static final String USER_MSG_CONCURRENCY_BUSY = "Report execution deferred: system is busy processing other reports. Please retry shortly.";
    // User-facing failure codes (report execution)
    public static final String USER_CODE_CRON_SKIP = "CRON_NOT_DUE";
    public static final String USER_CODE_CONFIG_MISSING = "CONFIG_MISSING";
    public static final String USER_CODE_NO_DATA = "NO_DATA";
    public static final String USER_CODE_DATA_SOURCE_DOWN = "DATA_SOURCE_DOWN";
    /** Failure code when a report query returns more rows than the configured limit. */
    public static final String USER_CODE_ROW_COUNT_EXCEEDED = "ROW_COUNT_EXCEEDED";
    /** Response message when the report data source cannot be reached. */
    public static final String MSG_DATA_SOURCE_UNAVAILABLE = "Data source is currently unavailable";
    /** Category of the in-app notifications raised for report runs. */
    public static final String NOTIFICATION_CATEGORY_REPORTS = "REPORTS";
    public static final String USER_CODE_AES_MISSING = "AES_KEY_MISSING";
    public static final String USER_CODE_GENERATION_ERROR = "REPORT_GENERATION_FAILED";
    public static final String USER_CODE_DELIVERY_ERROR = "DELIVERY_FAILED";
    public static final String USER_CODE_CONCURRENCY_BUSY = "EXECUTION_BUSY";
    // Job/queue user-facing messages
    public static final String JOB_NOT_FOUND_MSG = "Job not found";
    public static final String JOB_STATUS_FETCHED_MSG = "Job status fetched";
    public static final String JOB_ALREADY_COMPLETED_MSG = "Job already completed. Cannot cancel.";
    public static final String JOB_CANCEL_REQUESTED_MSG = "Cancellation requested successfully";
    public static final String JOB_REQUEUED_MSG = "Report job requeued successfully";
    public static final String JOB_STATUS_QUEUED = "QUEUED";
    public static final String JOB_ACCEPTED_MSG = "Your report is in queue. We will notify you once it is completed.";
    public static final String AUDIT_EVENT_JOB_ACCEPTED = "JOB_ACCEPTED";
    public static final String AUDIT_EVENT_JOB_STARTED = "JOB_STARTED";
    public static final String AUDIT_EVENT_JOB_COMPLETED = "JOB_COMPLETED";
    public static final String AUDIT_EVENT_JOB_FAILED = "JOB_FAILED";
    public static final String AUDIT_EVENT_JOB_CANCELLED = "JOB_CANCELLED";
    // Log messages
    public static final String LOG_REPORT_DISPATCHED_QUEUE = "Report dispatched to Queue";
    public static final String LOG_FAILURE_NOTIFICATION_SKIPPED_NO_RECIPIENTS = "Failure notification skipped: no recipients | product={} | report={}";
    public static final String LOG_FAILURE_NOTIFICATION_SKIPPED_NOT_EMAIL = "Failure notification skipped: delivery channel not email | channel={}";
    public static final String LOG_FAILURE_NOTIFICATION_DISPATCHING = "Dispatching failure notification | provider={} | product={} | report={}";
    // Delivery log messages
    public static final String LOG_DELIVERY_START = "[DELIVERY] sendToCommunicationChannelSync START | product={} | report={} | channel={}";
    public static final String LOG_DELIVERY_STORE_START = "[DELIVERY] STEP: DELIVERY_STORE_FILE starting...";
    public static final String LOG_DELIVERY_ALREADY_IN_S3 = "[DELIVERY] File already in S3 | path={}";
    public static final String LOG_DELIVERY_LOCAL_FILE = "[DELIVERY] Local file detected | path={}";
    public static final String LOG_DELIVERY_LOCAL_FILE_SIZE = "[DELIVERY] Local file size = {} bytes";
    public static final String LOG_DELIVERY_UPLOAD_S3 = "[DELIVERY] Uploading file to S3...";
    public static final String LOG_DELIVERY_S3_UPLOADED = "[DELIVERY] S3 upload completed | s3Path={}";
    public static final String LOG_DELIVERY_STEP_COMPLETE = "[DELIVERY] STEP COMPLETE: File stored in S3";
    public static final String LOG_DELIVERY_START_DELIVER = "[DELIVERY] Starting deliverFromS3...";
    public static final String LOG_DELIVERY_DELIVER_DONE = "[DELIVERY] deliverFromS3 completed";
    public static final String LOG_DELIVERY_SUCCESS = "[DELIVERY] sendToCommunicationChannelSync SUCCESS | product={} | report={} | durationMs={}";
    public static final String LOG_DELIVERY_FAILED = "[DELIVERY] FAILED | product={} | report={} | error={}";
    public static final String LOG_DELIVERY_END_FAILURE = "[DELIVERY] sendToCommunicationChannelSync END WITH FAILURE | product={} | report={}";
    public static final String LOG_DELIVERY_FROM_S3 = "[DELIVERY] deliverFromS3 called | product={} | fileName={} | s3Path={} | fileSize={} | channel={}";
    public static final String LOG_DELIVERY_SFTP_ENABLED = "[DELIVERY][SFTP] SFTP delivery enabled. Starting upload...";
    public static final String LOG_DELIVERY_SFTP_UPLOAD = "[DELIVERY][SFTP] Uploading file to SFTP...";
    public static final String LOG_DELIVERY_SFTP_DONE = "[DELIVERY][SFTP] Upload completed successfully.";
    public static final String LOG_DELIVERY_SFTP_SKIPPED = "[DELIVERY][SFTP] SFTP delivery skipped.";
    public static final String LOG_DELIVERY_EMAIL_ENABLED = "[DELIVERY][EMAIL] Email delivery enabled. Provider={}";
    public static final String LOG_DELIVERY_EMAIL_ATTACH_MODE = "[DELIVERY][EMAIL] Attachment mode={} (fileSize={} maxAllowed={})";
    public static final String LOG_DELIVERY_EMAIL_DOWNLOAD_S3 = "[DELIVERY][EMAIL] Downloading file from S3 as bytes for attachment...";
    public static final String LOG_DELIVERY_EMAIL_DOWNLOADED = "[DELIVERY][EMAIL] Downloaded {} bytes from S3. Sending email...";
    public static final String LOG_DELIVERY_EMAIL_LINK_ONLY = "[DELIVERY][EMAIL] File too large for attachment. Sending link-only email...";
    public static final String LOG_DELIVERY_EMAIL_DONE = "[DELIVERY][EMAIL] Email delivery completed successfully.";
    public static final String LOG_DELIVERY_EMAIL_SKIPPED = "[DELIVERY][EMAIL] Email delivery skipped. Channel={}";
    // Email dispatch log messages
    public static final String LOG_EMAIL_PREPARE = "Preparing email dispatch | product={} | report={} | attach={} | provider={}";
    public static final String LOG_EMAIL_SUBJECT_RESOLVED = "Email subject resolved | subject='{}' | recipients={} | cc={}";
    public static final String LOG_EMAIL_MODE_ATTACHMENT = "Email mode: ATTACHMENT | report={} | size={} bytes";
    public static final String LOG_EMAIL_ATTACHMENT_PREPARED = "Attachment prepared | filename={} | contentType={}";
    public static final String LOG_EMAIL_MODE_LINK = "Email mode: DOWNLOAD LINK | report={} | generating presigned URL";
    public static final String LOG_EMAIL_PRESIGNED_URL = "Presigned URL generated | report={} | path={}";
    public static final String LOG_EMAIL_DISPATCHING = "Dispatching email | provider={} | product={} | report={}";
    public static final String LOG_EMAIL_SMTP_SENT = "SMTP email sent successfully | product={} | report={}";
    public static final String LOG_EMAIL_MAILGUN_SENT = "Mailgun email sent successfully | product={} | report={}";
    public static final String LOG_EMAIL_DISPATCH_COMPLETED = "Email dispatch completed | product={} | report={} | provider={}";
    public static final String LOG_EMAIL_NO_RECIPIENTS = "Email dispatch failed — no recipients configured | product={} | report={}";
    public static final String LOG_EMAIL_UNSUPPORTED_PROVIDER = "Unsupported email provider | provider={} | product={}";
    public static final String LOG_DELIVERY_FALLBACK = "Delivery fallback triggered | report={}";
    // Resilience4j instance names
    public static final String RETRY_REPORT_DELIVERY = "report-delivery-retry";
    public static final String CB_REPORT_DELIVERY = "report-delivery-cb";
    public static final String CB_S3 = "s3-cb";
    public static final String RETRY_S3 = "s3-retry";
    public static final String TL_S3 = "s3-tl";
    public static final String CB_SFTP = "sftp-cb";
    public static final String RETRY_SFTP = "sftp-retry";
    public static final String TL_SFTP = "sftp-tl";
    public static final String CB_SMTP = "smtp-cb";
    public static final String TL_SMTP = "smtp-tl";
    public static final String CB_MAILGUN = "mailgun-cb";
    public static final String TL_MAILGUN = "mailgun-tl";
    // Audit/CustomField logs
    public static final String LOG_AUDIT_PERSIST_FAILED = "Failed to persist audit log entry";
    public static final String LOG_CUSTOM_FIELD_SAVE_DB_ERROR = "Database error while saving custom field config";
    public static final String LOG_CUSTOM_FIELD_SAVE_UNEXPECTED = "Unexpected error while saving custom field config";
    public static final String LOG_CUSTOM_FIELD_UPDATING = "Updating CustomFieldConfig id={} version={}";
    public static final String LOG_CUSTOM_FIELD_UPDATE_DB_ERROR = "Database error while updating custom field config";
    public static final String LOG_CUSTOM_FIELD_UPDATE_UNEXPECTED = "Unexpected error while updating custom field config";
    public static final String LOG_CUSTOM_FIELD_DELETE_DB_ERROR = "Database error while deleting custom field config, id={}";
    public static final String LOG_CUSTOM_FIELD_DELETE_UNEXPECTED = "Unexpected error while deleting custom field config, id={}";
    public static final String LOG_CUSTOM_FIELD_FETCH_DB_ERROR = "Database error while fetching CustomFieldConfig for product={}";
    public static final String LOG_CUSTOM_FIELD_FETCH_UNEXPECTED = "Unexpected error while fetching CustomFieldConfig for product={}";
    public static final String LOG_CUSTOM_FIELD_FIELDS_DB_ERROR = "Database error while fetching fields for product={} and collection={}";
    public static final String LOG_CUSTOM_FIELD_FIELDS_UNEXPECTED = "Unexpected error while fetching fields for product={} and collection={}";
    // File storage logs/errors
    public static final String LOG_FILE_STORE = "Storing file: {}, product: {}";
    public static final String LOG_FILE_SAVED = "File saved successfully to {}";
    public static final String ERR_FILE_TRAVERSAL = "File path traversal detected";
    public static final String ERR_FILE_NOT_READABLE = "File not readable: ";
    public static final String ERR_FILE_LOAD_TRUSTED = "Failed to load trusted file: ";
    // Report config logs/errors
    public static final String LOG_FETCH_SYSTEM_CONFIG = "Fetching system configuration | productName={}";
    public static final String LOG_NO_SYSTEM_CONFIG = "No SystemConfiguration found for productName={}";
    public static final String LOG_SYSTEM_CONFIG_FETCHED = "SystemConfiguration fetched successfully | productName={} | id={}";
    public static final String ERR_REPORTS_CONFIG_NOT_FOUND = "ReportsConfiguration not found for product: ";
    public static final String ERR_NO_ACTIVE_REPORT_CONFIG = "No active report configuration found";
    public static final String ERR_REPORT_SPEC_HISTORY_NOT_FOUND = "ReportSpec history not found for reportCode=%s, version=%s";
    public static final String ERR_REPORT_SPEC_HISTORY_RESTORE = "Failed to restore ReportSpec from history";
    public static final String LOG_LOAD_REPORTSPEC = "Loading ReportSpec from configuration | productName={} | outputFileName={}";
    public static final String LOG_CONFIG_LOOKUP = "Executing configuration lookup with criteria: {}";
    public static final String LOG_NO_REPORTS_CONFIG = "No ReportsConfiguration found for productName='{}'. Cannot load ReportSpec '{}'.";
    public static final String LOG_NO_REPORT_SPECS = "ReportsConfiguration found for product='{}' but no reportSpecifications defined.";
    public static final String LOG_REPORT_SPECS_FOUND = "Found {} ReportSpec items under product='{}'. Searching for outputFileName='{}'.";
    public static final String LOG_REPORTSPEC_NOT_FOUND = "ReportSpec not found inside configuration | productName={} | outputFileName={}";
    public static final String LOG_REPORTSPEC_LOADED = "ReportSpec loaded successfully | outputFileName={} | cronExpr={} | frequency={}";
    public static final String LOG_REPORTSPEC_LOAD_FAILED = "Failed to load ReportSpec | productName={} | outputFileName={} | reason={}";
    // Report data logs
    public static final String LOG_FETCH_REPORT_DATA = "Fetching report data | dbType={} | report={}";
    // Report generation logs/errors
    public static final String ERR_AES_MISSING_REPORT_GEN = "AES key is missing or empty. Report generation aborted.";
    public static final String ERR_AES_MISSING_PREVIEW = "AES key is missing or empty. Preview report aborted.";
    public static final String ERR_PREVIEW_LIMIT_REACHED = "Preview limit reached";
    public static final String LOG_REPORT_GENERATION_FAILED = "Report generation failed | report={} | format={} | recordsProcessed={}";
    public static final String LOG_REPORT_TPS = "Report TPS | report={} | format={} | records={} | durationMs={} | TPS={}";
    public static final String LOG_PREVIEW_GENERATION_FAILED = "Preview generation failed | report={} | format={} | recordsProcessed={}";
    public static final String LOG_PREVIEW_TPS = "Preview Report TPS | report={} | format={} | records={} | durationMs={} | TPS={}";
    // Report job orchestrator logs
    public static final String LOG_REPORT_JOB_TRIGGERED = "[REPORT-JOB] Triggered execution | metadataId={}";
    public static final String LOG_REPORT_JOB_METADATA_NOT_FOUND = "[REPORT-JOB] Metadata not found | metadataId={}";
    public static final String LOG_REPORT_JOB_METADATA_LOADED = "[REPORT-JOB] Loaded metadata | metadataId={} | product={} | reportCode={} | version={}";
    public static final String LOG_REPORT_JOB_MARK_IN_PROGRESS = "[REPORT-JOB] Marking job IN_PROGRESS | metadataId={}";
    public static final String LOG_REPORT_JOB_PIPELINE_START = "[REPORT-JOB] Starting pipeline execution | metadataId={} | product={} | reportCode={}";
    public static final String LOG_REPORT_JOB_PIPELINE_SUCCESS = "[REPORT-JOB] Pipeline execution completed successfully | metadataId={}";
    public static final String LOG_REPORT_JOB_EXECUTION_FAILED = "[REPORT-JOB] Execution failed | metadataId={} | reason={}";
    public static final String LOG_REPORT_JOB_FINISHED = "[REPORT-JOB] Job finished | metadataId={} | status={} | durationMs={}";
    // Report metadata logs
    public static final String LOG_METADATA_CREATE = "Creating metadata record | productName={} | fileName={} | format={} | channel={}";
    public static final String LOG_METADATA_CREATED_PRE_PERSIST = "Metadata created (pre-persist): {}";
    public static final String LOG_METADATA_CREATE_FAILED = "Failed to create metadata record for file={} | product={} | reason={}";
    public static final String LOG_EXECUTION_FAILING = "Failing report execution | report={} | reason={}";
    public static final String LOG_EXECUTION_FAIL_UPDATE_ERROR = "Error while marking report as FAILED | report={}";
    public static final String LOG_EXECUTION_SUCCESS_MARK = "Marking execution SUCCESS | scheduleType={} | previousRuns={} | previousSuccess={}";
    public static final String LOG_EXECUTION_SUCCESS_RECORDED = "Execution SUCCESS recorded | scheduleType={} | totalRuns={} | successCount={} | rate={} | lastExecutedAt={}";
    public static final String LOG_EXECUTION_SUCCESS_UPDATE_ERROR = "Error updating execution SUCCESS | scheduleType={} | reason={}";
    public static final String LOG_EXECUTION_FAILURE_MARK = "Marking execution FAILURE | scheduleType={} | previousRuns={} | previousSuccess={}";
    public static final String LOG_EXECUTION_FAILURE_RECORDED = "Execution FAILURE recorded | scheduleType={} | totalRuns={} | successCount={} | rate={}";
    public static final String LOG_EXECUTION_FAILURE_UPDATE_ERROR = "Error updating execution FAILURE | scheduleType={} | reason={}";
    public static final String LOG_EXECUTION_STATS_SAVE_START = "Saving updated execution stats for report='{}' | product={}";
    public static final String LOG_PARENT_REPORT_CONFIG_NOT_FOUND = "Parent ReportsConfiguration not found for product={} and report={}";
    public static final String LOG_NO_REPORT_SPECS_IN_PARENT = "No ReportSpecifications found in parent config for product={}";
    public static final String LOG_REPORTSPEC_STATS_NOT_FOUND = "ReportSpec with outputFileName='{}' not found in parent configuration. No stats updated.";
    public static final String LOG_EXECUTION_STATS_PERSISTED = "Execution stats persisted for report='{}' | product={} | runs={} | success={} | rate={}";
    public static final String LOG_EXECUTION_STATS_PERSIST_FAILED = "Failed to persist execution stats for report='{}' | product={} | reason={}";
    public static final String LOG_TEMP_FILE_DELETED = "Temp file deleted successfully: {}";
    public static final String LOG_TEMP_FILE_DELETE_FAILED = "Failed to delete temp file: {}";
    public static final String ERR_JOB_CANCELLED = "Job cancelled by user";
    public static final String LOG_REPORT_CONFIG_NOT_FOUND_DELETED = "Report configuration not found or already deleted. ID={}";
    public static final String LOG_REPORT_CONFIG_SOFT_DELETED = "Soft deleted report configuration successfully. ID={}";
    public static final String LOG_STATS_ERROR = "Error";
    public static final String LOG_STATS_BUCKET_FAILED = "Bucket failed for report {}";
    public static final String LOG_STATS_DELIVERY_FETCH = "Fetching delivery channel performance for date: {}";
    public static final String LOG_STATS_DELIVERY_ERROR = "Error fetching delivery channel performance: ";
    public static final String LOG_AES_PRETOKEN_REQUEST_RECEIVED = "AES pre-token request received | correlationId={}";
    public static final String LOG_INVALID_AES_REQUEST = "Invalid AES request | correlationId={}";
    public static final String LOG_AES_INFRA_FAILURE = "Infrastructure failure while generating AES key | correlationId={}";
    public static final String LOG_AES_PRETOKEN_FAILED = "AES key generation failed | correlationId={}";
    public static final String LOG_AES_UNEXPECTED_ERROR = "Unexpected AES error | correlationId={}";
    public static final String LOG_SYSTEM_CONFIG_CREATED = "created..........{}";
    public static final String LOG_SYSTEM_CONFIG_UPDATED = "updatedConfig..........{}";
    public static final String LOG_SYSTEM_CONFIG_FETCHING_PAGE = "Fetching system configs with page={}, size={}";
    public static final String LOG_SYSTEM_CONFIG_FETCH_BY_ID = "Fetching system config by ID={}, updEncryptionIndex={}";
    public static final String LOG_TEST_CONNECTION_REQUEST = "testConnections received request: {}";
    public static final String LOG_PARSED_DATABASE_CONFIG = "Parsed DatabaseConfig: {}";
    public static final String LOG_DATABASE_CONFIG = "databaseConfig......{}";
    public static final String LOG_MONGO_SELECTED_IGNORE_DREMIO = "MongoDB selected -> ignoring Dremio-specific fields";
    public static final String LOG_DREMIO_SELECTED_IGNORE_MONGO = "Dremio selected -> ignoring MongoDB-specific fields";
    public static final String LOG_SYSTEM_CONFIG_ROLLBACK_ERROR = "Error rolling back system config for product={} version={}";
    public static final String LOG_RELOAD_CUSTOMFIELDS_REQUEST = "reload CustomFieldCollectionData received request: {}";
    public static final String LOG_TEMPLATE_PREVIEW_ERROR = "Error generating preview";
    public static final String LOG_DOWNLOAD_REPORT_REQUEST = "Received download report request: {}";
    public static final String LOG_ERROR_PARSING_S3_KEY = "Error parsing S3 object key: {}";
    public static final String LOG_FINAL_S3_KEY = "Final S3 object key used for presigned URL: {}";
    public static final String LOG_ERROR_DOWNLOADING_REPORT = "Error downloading report: {}";
    public static final String LOG_FINAL_METADATA = "Final Metadata | {}";
    public static final String LOG_DATA_SOURCE_NULL = "Data source is null | No cursor returned from fetchData()";
    public static final String LOG_DATA_SOURCE_EMPTY = "Data source has no records | Iterator initialized but empty";
    public static final String LOG_DATA_SOURCE_READY = "Data source ready | Records available for processing";
    // SystemConfigurationServiceImpl logs
    public static final String LOG_SYS_CONFIG_CREATE_OR_UPDATE = "createOrUpdateSystemConfiguration invoked | product={} | action={}";
    public static final String LOG_SYS_CONFIG_FINAL_SUBMIT_EARLY = "FINAL_SUBMIT received before last step (step={}). Treating as AUTO_SAVE for product={}";
    public static final String LOG_SYS_CONFIG_FINAL_SUBMIT_EARLY_CONVERT = "Early FINAL_SUBMIT detected (step {}). Converting to AUTO_SAVE for product={}";
    public static final String LOG_SYS_CONFIG_EXISTING_FOUND = "Existing configuration found | product={} | active={} | version={}";
    public static final String LOG_SYS_CONFIG_FINAL_SUBMIT_DECRYPT_START = "FINAL_SUBMIT received - starting decryption validation | product={}";
    public static final String LOG_SYS_CONFIG_FINAL_SUBMIT_DECRYPT_FAILED_UPDATE = "FINAL_SUBMIT decrypt failed (update flow)";
    public static final String LOG_SYS_CONFIG_UPDATED = "Configuration updated | product={} | active={} | version={}";
    public static final String LOG_SYS_CONFIG_CREATE_NEW = "No existing configuration found - creating new | product={} | action={}";
    public static final String LOG_SYS_CONFIG_FINAL_SUBMIT_DECRYPT_FAILED_CREATE = "FINAL_SUBMIT decrypt failed (create flow)";
    public static final String LOG_SYS_CONFIG_CREATED = "Configuration created successfully | product={} | active={} | version={}";
    public static final String LOG_SYS_CONFIG_UPDATE_INVOKED = "Update SystemConfiguration invoked | id={} | product={} | action={}";
    public static final String LOG_SYS_CONFIG_NOT_FOUND = "SystemConfiguration not found | id={}";
    public static final String LOG_SYS_CONFIG_EXISTING_LOADED = "Existing configuration loaded | id={} | version={} | active={}";
    public static final String LOG_SYS_CONFIG_FINAL_SUBMIT_VALIDATE_INDEX = "FINAL_SUBMIT detected - validating encryption index | id={}";
    public static final String LOG_SYS_CONFIG_MISSING_ENCRYPTION_INDEX = "Missing encryption index for FINAL_SUBMIT | id={}";
    public static final String LOG_SYS_CONFIG_DECRYPT_START = "Decrypting sensitive fields safely | id={}";
    public static final String LOG_SYS_CONFIG_DECRYPT_SUCCESS = "Sensitive fields decrypted successfully | id={}";
    public static final String LOG_SYS_CONFIG_DECRYPT_FAILED = "Decryption failed during FINAL_SUBMIT | id={}";
    public static final String LOG_SYS_CONFIG_SEMANTIC_EVAL = "Semantic change evaluation | id={} | semanticChange={}";
    public static final String LOG_SYS_CONFIG_SEMANTIC_CHANGE = "Meaningful change detected - saving history | id={}";
    public static final String LOG_SYS_CONFIG_VERSION_INCREMENTED = "Version incremented | id={} | newVersion={}";
    public static final String LOG_SYS_CONFIG_NO_SEMANTIC_CHANGE = "No semantic change - updating lastModifiedAt | id={}";
    public static final String LOG_SYS_CONFIG_APPLY_DEFAULTS = "Applying template defaults | id={} | action={}";
    public static final String LOG_SYS_CONFIG_UPDATED_SUMMARY = "SystemConfiguration updated successfully | id={} | version={} | active={}";
    public static final String LOG_SYS_CONFIG_UPDATED_DETAIL = "SystemConfiguration updated successfully | entity={}";
    public static final String LOG_SYS_CONFIG_ENCRYPTION_INDEX_INVALID = "Invalid encryption index while encrypting response. id={}";
    public static final String LOG_SYS_CONFIG_ENCRYPT_RESPONSE_FAILED = "Failed to encrypt system configuration response. id={}";
    public static final String LOG_SYS_CONFIG_FETCH_ALL_PRODUCT_NAMES = "Fetching all product names from SystemConfiguration";
    public static final String LOG_SYS_CONFIG_ALL_CONFIGS = "allConfigs.....{}";
    public static final String LOG_SYS_CONFIG_NO_ACTIVE = "No active SystemConfiguration records found";
    public static final String LOG_SYS_CONFIG_CONFIGURED_PRODUCTS = "configuredProducts.....{}";
    public static final String LOG_STORAGE_VALIDATION_FAILED = "Storage validation failed";
    public static final String LOG_CUSTOM_FIELD_NO_CHANGES = "No changes detected for product={}, skipping override";
    public static final String LOG_CUSTOM_FIELD_EXCEL_DB_ERROR = "Database error while saving custom field config from Excel";
    public static final String LOG_CUSTOM_FIELD_EXCEL_UNEXPECTED = "Unexpected error while saving custom field config from Excel";
    public static final String LOG_TEMPLATE_ARCHIVED = "Archived TemplateConfig with ID: {}";
    public static final String LOG_TEMPLATE_ARCHIVE_FAILED = "Failed to archive TemplateConfig with ID: {}";
    // Mailgun / EmailGun logs/errors
    public static final String MAILGUN_POOL_KEY_PREFIX = "MAILGUN|";
    public static final String LOG_MAILGUN_POOL_CREATE = "Creating pooled Mailgun config for product {}";
    public static final String LOG_UNIREST_TIMEOUTS = "Unirest timeouts configured: connect=15s, read=60s";
    public static final String LOG_MAILGUN_BUILD_REQUEST = "Building Mailgun request for product: {}, subject: {}";
    public static final String LOG_MAILGUN_BUILD_REQUEST_FAILED = "Failed to build Mailgun request for product: {}";
    public static final String LOG_MAILGUN_SCHEDULE_ATTACHMENT = "Scheduling Mailgun email with byte[] attachment for product: {}";
    public static final String LOG_MAILGUN_SEND_NO_ATTACHMENT_FAILED = "Failed to send email (no attachment) for product {}: {}";
    public static final String LOG_MAILGUN_ATTACHMENT_EMPTY = "Attachment bytes empty for product {} - sending without attachment";
    public static final String ERR_MAILGUN_STATUS_PREFIX = "Mailgun failed with status ";
    public static final String ERR_MAILGUN_STATUS_BODY = " body: ";
    public static final String FIELD_HTML = "html";
    // SMTP logs
    public static final String LOG_SMTP_CONFIG = "[SMTP] Config | host={} port={} user={} from={} auth={} startTLS={} ssl={}";
    public static final String LOG_SMTP_PREPARE_ASYNC = "[SMTP] Preparing async send | product={} subject={} filename={}";
    public static final String LOG_SMTP_ASYNC_STARTED = "[SMTP] Async thread started | product={} | bytes={}";
    public static final String LOG_SMTP_TO_RECIPIENTS = "[SMTP] To recipients = {}";
    public static final String LOG_SMTP_CC_RECIPIENTS = "[SMTP] CC recipients = {}";
    public static final String LOG_SMTP_FROM_ADDRESS = "[SMTP] Using FROM address = {}";
    public static final String LOG_SMTP_SENDING = "[SMTP] Sending email now via JavaMailSender...";
    public static final String LOG_SMTP_SENT_SUCCESS_DETAIL = "[SMTP] SENT SUCCESS | product={} subject={} filename={} size={}";
    public static final String LOG_SMTP_AUTH_FAILED_DETAIL = "[SMTP] AUTH FAILED | user={} | msg={}";
    public static final String LOG_SMTP_SEND_FAILED_DETAIL = "[SMTP] SEND FAILED | msg={}";
    // Connection pool logs
    public static final String LOG_POOL_CREATE = "Creating pooled connection: {}";
    public static final String LOG_POOL_CLOSE_FAILED = "Failed to close pooled object";
    public static final String LOG_REPORTHUB_SHUTDOWN = "Shutting down ReportHub gracefully";
    // CORS
    public static final String API_PATH_PATTERN = "/**";
    public static final String ORIGIN_LOCALHOST_4200 = "http://localhost:4200";
    public static final String[] CORS_ALLOWED_ORIGINS = {ORIGIN_LOCALHOST_4200};
    public static final String METHOD_GET = "GET";
    public static final String METHOD_POST = "POST";
    public static final String METHOD_PUT = "PUT";
    public static final String METHOD_DELETE = "DELETE";
    public static final String METHOD_OPTIONS = "OPTIONS";
    public static final String[] CORS_ALLOWED_METHODS = {METHOD_GET, METHOD_POST, METHOD_PUT, METHOD_DELETE, METHOD_OPTIONS};
    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String HEADER_CONTENT_TYPE = "Content-Type";
    public static final String HEADER_X_TIMEZONE = "X-Timezone";
    public static final String[] CORS_ALLOWED_HEADERS = {HEADER_AUTHORIZATION, HEADER_CONTENT_TYPE, HEADER_X_TIMEZONE};
    public static final long CORS_MAX_AGE_SECONDS = 3600;
    // Core Mongo logs
    public static final String LOG_FETCH_ENTITIES = "Fetching all entities of type: {}";
    public static final String LOG_FETCHED_RECORDS = "Fetched {} records";
    public static final String LOG_DB_SIMULATE_DELAY_CREATE = "Simulating delay before DB access... You have 60 seconds to stop MongoDB.....";
    public static final String LOG_DB_SIMULATE_DELAY_UPDATE = "Simulating delay before DB access... You have 60 seconds to stop MongoDB.....{}";
    //	public static final String LOG_DB_CONNECTION_FAILED = "Database connection failed: {}";
    public static final String LOG_DB_MONGO_ERROR = "MongoDB-specific error: {}";
    public static final String LOG_DB_GENERAL_ACCESS_ERROR = "General database access error: {}";
    public static final String LOG_DB_MONGO_EXCEPTION = "MongoDB exception occurred: {}";
    public static final String LOG_DB_GENERAL_FIND_ERROR = "General database error during find operation: {}";
    public static final String LOG_REDIS_CACHE_CLEARED = "Cleared Redis cache for: {}";
    // AESUtil messages
    public static final String LOG_AES_ENCRYPT_TOKEN_FAILED = "Exception from SwitchEncDcr-->encryTokenPanNo ";
    public static final String LOG_AES_DECRYPT_TOKEN_FAILED = "Exception from SwitchEncDcr-->decryTokenPanNo ";
    public static final String ERR_AES_GCM_INIT_FAILED = "Failed to initialize AES-GCM cipher";
    public static final String ERR_PLAINTEXT_EMPTY = "plainText must not be empty";
    public static final String ERR_AES_KEY_EMPTY = "AES key must not be empty";
    public static final String ERR_ENCRYPTION_FAILED = "Encryption failed";
    public static final String ERR_ENCRYPTED_BASE64_EMPTY = "encryptedBase64 must not be empty";
    public static final String ERR_INVALID_ENCRYPTED_PAYLOAD_FORMAT = "Invalid encrypted payload format";
    //	public static final String ERR_INVALID_ENCRYPTED_PAYLOAD = "Invalid encrypted payload";
    public static final String ERR_DECRYPTION_INVALID_KEY = "Decryption failed due to invalid key or corrupted data";
    public static final String ERR_DECRYPTION_FAILED = "Decryption failed";
    public static final String ERR_DATA_NULL = "data must not be null";
    public static final String ERR_ENCRYPTED_DATA_EMPTY = "encryptedData must not be empty";
    public static final String ERR_DECRYPTION_OPERATION_FAILED = "Decryption operation failed";
    public static final String ERR_ENCRYPTION_OPERATION_FAILED = "Encryption operation failed";
    // JWT logs/values
    public static final String JWT_BEARER_PREFIX = "Bearer ";
    public static final String JWT_SUB_CLAIM = "sub";
    public static final String LOG_JWT_VERIFY_FAILED = "Failed to verify JWT for audit logging; falling back to unknown user";
    public static final String LOG_JWT_SECRET_MISSING = "JWT secret not configured; decoding token without signature verification for audit logging";
    public static final String LOG_JWT_DECODE_FAILED = "Failed to decode JWT for audit logging";
    // Cron evaluator logs
    public static final String LOG_CRON_EVALUATE = "Evaluating shouldExecute | cronExpr={} | now={} | lastExecutedAt={}";
    public static final String LOG_CRON_EMPTY = "Cron expression is null or empty, skipping execution";
    public static final String LOG_CRON_NEXT_NULL = "Cron returned null for nextExec, skipping execution";
    public static final String LOG_CRON_NEXT_AFTER_NOW = "Next execution time {} is after now {}, not executing";
    public static final String LOG_CRON_ALREADY_EXECUTED = "Already executed at {} which is >= nextExec {}, skipping";
    public static final String LOG_CRON_EXECUTION_ALLOWED = "Execution allowed | nextExec={} | lastExecutedAt={}";
    public static final String LOG_CRON_EVALUATE_ERROR = "Error evaluating shouldExecute | cronExpr={} | reason={}";
    // Document mapper logs
    public static final String LOG_DOC_CONVERT_KEYS = "Converting Document with keys: {}";
    public static final String LOG_DOC_PROCESS_KEY = "Processing key={} | valueType={}";
    public static final String LOG_DOC_CONVERT_ERROR = "Error converting document. Keys={} | reason={}";
    public static final String LOG_NORMALIZE_NULL = "Normalizing null value";
    public static final String LOG_NORMALIZE_DATE = "Normalizing Date -> {}";
    public static final String LOG_NORMALIZE_LONG = "Normalizing Long -> {}";
    public static final String LOG_NORMALIZE_OBJECT_ID = "Normalizing ObjectId -> {}";
    public static final String LOG_NORMALIZE_TOSTRING = "Normalizing value.toString() -> {}";
    public static final String LOG_NORMALIZE_ERROR = "Error normalizing value={} | type={} | reason={}";
    public static final String NULL_STRING = "null";
    // Report file name builder
    public static final String LOG_REPORT_FILENAME_BUILD = "Building report file name | format={}";
    public static final String LOG_REPORT_FILENAME_GENERATED = "Report file name generated: {}";
    public static final String LOG_REPORT_FILENAME_BUILD_FAILED = "Failed to build report file name | reason={}";
    public static final String FILE_TIMESTAMP_PATTERN_UTC = "yyyyMMdd'T'HHmmss'Z'";
    public static final String DEFAULT_SEQUENCE = "0001";
    public static final String DEFAULT_VERSION_LABEL = "v1";
    // Iterator builder logs/errors
    public static final String LOG_ITERATOR_GENERIC = "Using generic iterator (Dremio/SQL) source";
    public static final String LOG_ITERATOR_MONGO = "Using Mongo cursor source";
    public static final String ERR_NO_CURSOR_OR_ITERATOR = "No cursor or iterator present in ReportDataSource";
    // HelperUtil / AES pre-token
    public static final int AES_KEY_SIZE_256 = 256;
    public static final String KEY_AES = "aes_key";
    public static final String ERR_AES_KEY_GENERATED_EMPTY = "Generated AES key is null or empty";
    public static final String ERR_AES_PERSIST_FAILED = "Failed to persist AES key in temporary storage";
    public static final String LOG_AES_PERSIST_FAILED = "Failed to persist AES key";
    public static final String LOG_AES_KEY_GENERATION_FAILED = "AES key generation failed";
    public static final String ERR_AES_PRETOKEN_GENERATION_FAILED = "Unable to generate AES pre-token key";
    // Execution pipeline / scheduler logs
    public static final String LOG_DELIVERY_CIRCUIT_OPEN = "Delivery circuit OPEN | report={} | reason={}";
    public static final String LOG_EXECUTION_START = "Starting execution pipeline for report='{}' | product={} | skipCronCheck={}";
    public static final String LOG_CONCURRENCY_INTERRUPTED = "Concurrency limiter interrupted | report={}";
    public static final String LOG_CONCURRENCY_REJECTED = "Concurrency limiter rejected | product={} | report={}";
    public static final String LOG_REPORT_EXECUTION_FAILED = "Report execution failed | report={}";
    public static final String LOG_SKIP_INACTIVE_SPEC = "Skipping inactive ReportSpec {}";
    public static final String LOG_CRON_CHECK_FAILED_SPEC = "CRON check failed, skipping execution for {}";
    public static final String ERR_TRACKER_STEP_NULL_COMPLETED = "ReportExecutionStep cannot be null while marking COMPLETED";
    public static final String ERR_TRACKER_STEP_NULL_FAILED = "ReportExecutionStep cannot be null while marking FAILED";
    public static final String LOG_TRACKER_CREATED = "New Tracker Created | key={} | correlationId={}";
    public static final String LOG_TRACKER_REMOVED = "Tracker Removed from BUS | key={} | correlationId={}";
    public static final String LOG_TRACKER_REMOVE_MISSING = "Attempted to remove tracker but not found | key={}";
    public static final String ERR_METADATA_NOT_FOUND = "Metadata not found";
    public static final String LOG_RETRY_SCHEDULER_TRIGGERED = "Retry Scheduler triggered";
    public static final String LOG_RETRY_NONE_FOUND = "No retryable reports found";
    public static final String LOG_RETRY_FAILED = "Retry failed for metadataId={}";
    public static final String LOG_RETRYING_REPORT = "Retrying report | metadataId={} | attempt={}/{}";
    public static final String LOG_RETRY_EXHAUSTED = "Retry exhausted | metadataId={} | reason={}";
    public static final String LOG_SCHEDULER_TRIGGERED = "Report scheduler triggered at {}";
    public static final String LOG_SCHEDULER_NO_CONFIGS = "No report configurations found";
    public static final String LOG_SCHEDULER_CONFIGS_COUNT = "Report scheduler triggered. Total report configurations: {}";
    public static final String LOG_SCHEDULER_NO_SPECS = "No report specifications found for product: {}. Skipping configuration.";
    public static final String LOG_SCHEDULER_PROCESS_PRODUCT = "Processing product: {} | Total report specs: {}";
    public static final String LOG_SCHEDULER_SCHEDULE_REPORT = "Scheduling report execution | Product: {} | ReportName: {} | ReportId: {} | TriggerTime: {}";
    public static final String ERR_DELIVERY_CIRCUIT_OPEN_PREFIX = "Delivery circuit open: ";
    public static final String LOCK_KEY_PREFIX_REPORT_EXEC = "REPORT_EXEC_";
    public static final String MSG_CRON_CHECK_PASSED = "CRON check passed";
    public static final String ERR_TRACKER_NOT_FOUND = "Tracker not found";
    public static final String REPORT_TRACKER_KEY_SEPARATOR = "|";
    public static final String LOCK_KEY_PREFIX_REPORT_RETRY = "REPORT_RETRY_";
    public static final String ERR_RETRY_IN_PROGRESS = "Retry already in progress";
    public static final String ERR_REPORT_NOT_RETRYABLE = "Report is not retryable";
    public static final String ERR_MAX_RETRY_EXCEEDED = "Max retry attempts exceeded";
    public static final String KEYSTORE_TYPE_PKCS12 = "PKCS12";
    public static final String ERR_KEYSTORE_NOT_FOUND_PREFIX = "Keystore file not found in classpath: ";
    public static final String ERR_UNSUPPORTED_DB_TYPE_PREFIX = "Unsupported database type: ";
    public static final String ERR_DREMIO_FETCH_DATA_PREFIX = "Failed to fetch Dremio data for dataset: ";
    public static final String ERR_DREMIO_CURSOR_FETCH_PREFIX = "Failed to fetch Dremio cursor for dataset: ";
    public static final String ERR_DREMIO_REASON_PREFIX = " | reason: ";
    public static final String ERR_DREMIO_MESSAGE_SEPARATOR = " | ";
    // CSV writer errors
    public static final String ERR_DOCS_NULL = "docs";
    public static final String ERR_OUTPUT_STREAM_NULL = "outputStream";
    public static final String ERR_UNKNOWN_REPORT_TYPE_PREFIX = "Unknown report type: ";
    public static final String ERR_HEADERS_MISSING = "Headers missing in ReportSpec";
    public static final String ERR_PAYMENT_NETWORKS_EMPTY = "Payment networks are empty";
    public static final String ERR_TRANSACTION_RULES_EMPTY = "Transaction rules are empty";
    public static final String ERR_INVALID_FREQUENCY_INPUT_PREFIX = "Invalid frequency from input: ";
    // Dashboard logs/errors
    public static final String LOG_DASHBOARD_NO_BUILDERS = " No ChartBuilders registered!";
    public static final String LOG_DASHBOARD_BUILDER_LOADED = " Loaded ChartBuilder for type: {}";
    public static final String ERR_WIDGET_CONFIG_NULL = "Widget config cannot be null";
    public static final String LOG_DASHBOARD_RENDERING = " Rendering widgetId={}, name={}, chartType={}";
    public static final String LOG_DASHBOARD_WIDGET_FULL = " Full widget config: {}";
    public static final String ERR_WIDGET_CHART_TYPE_REQUIRED = "chartType is mandatory in widget config";
    public static final String LOG_DASHBOARD_RAW_SIZE = " Raw aggregation result size: {}";
    public static final String LOG_DASHBOARD_RAW_DATA = " Raw aggregation data: {}";
    public static final String ERR_UNSUPPORTED_CHART_TYPE_PREFIX = "Unsupported chart type: ";
    public static final String ERR_SUPPORTED_TYPES_PREFIX = ". Supported types: [";
    public static final String ERR_SUPPORTED_TYPES_SUFFIX = "]";
    public static final String LOG_DASHBOARD_USING_BUILDER = "Using ChartBuilder: {}";
    public static final String LOG_DASHBOARD_BUILD_DONE = " Chart build completed for widgetId={}";
    public static final String LOG_DASHBOARD_FINAL_RESPONSE = "Final chart response: {}";
    public static final String LOG_DASHBOARD_FINAL_CRITERIA = " Final Mongo Criteria: {}";
    public static final String ERR_UNSUPPORTED_AGG_PREFIX = "Unsupported aggregation: ";
    public static final String FIELD_TENANT_ID = "tenantId";
    public static final String FIELD_MERCHANT_ID = "merchantId";
    public static final String ERR_UNSUPPORTED_OPERATOR_PREFIX = "Unsupported operator: ";
    public static final String ERR_DATE_FIELD_REQUIRED = "dateField must be provided";
    public static final String ERR_UNSUPPORTED_FREQUENCY_PREFIX = "Unsupported frequency: ";
    // Dremio auth
    public static final String DREMIO_LOGIN_PATH = "/apiv2/login";
    public static final String DREMIO_LOGIN_USER = "userName";
    public static final String DREMIO_LOGIN_PASSWORD = "password";
    public static final String DREMIO_TOKEN = "token";
    public static final String LOG_DREMIO_LOGIN_SUCCESS = "✅ Dremio login successful";
    public static final String LOGIN_SUCCESS = "login successful";

    // Dremio catalog
    public static final String DREMIO_CATALOG_BY_PATH = "/api/v3/catalog/by-path/";
    public static final String FOLDER = "/folder/";
    public static final String DREMIO_CATALOG_BASE = "/api/v3/catalog/";
    public static final String LOG_DREMIO_FETCH_FOLDERS = "Fetching Dremio folders | url={}";
    public static final String LOG_DREMIO_BODY_NULL = "Dremio catalog response body is NULL";
    public static final String LOG_DREMIO_CHILDREN_INVALID = "'children' missing or invalid | body={}";
    public static final String LOG_DREMIO_CHILDREN_COUNT = "Catalog children count={}";
    public static final String LOG_DREMIO_FOLDER_NO_PATH = "Folder without valid path | child={}";
    public static final String LOG_DREMIO_FOLDER_LAST_NULL = "Folder path last element is null | child={}";
    public static final String LOG_DREMIO_FOLDERS_SUCCESS = "Folders fetched successfully | source={} | count={}";
    public static final String LOG_DREMIO_FETCH_COLUMNS = "Fetching dataset columns from Dremio | dataset={}.{}.{} (NO QUERY)";
    public static final String LOG_DREMIO_RESOLVE_DATASET_ID = "Resolving dataset ID | url={}";
    public static final String ERR_DREMIO_DATASET_ID_RESOLVE = "Failed to resolve dataset ID from Dremio catalog";
    public static final String LOG_DREMIO_DATASET_ID_RESOLVED = "Dataset ID resolved | datasetId={}";
    public static final String LOG_DREMIO_FETCH_METADATA = "Fetching dataset metadata | url={}";
    public static final String ERR_DREMIO_METADATA_FETCH = "Failed to fetch dataset metadata from Dremio";
    public static final String LOG_DREMIO_SCHEMA_PHYSICAL = "Detected PHYSICAL_DATASET schema";
    public static final String LOG_DREMIO_SCHEMA_VIRTUAL = "Detected VIRTUAL_DATASET schema";
    public static final String LOG_DREMIO_SCHEMA_MISSING = "No schema fields found | response={}";
    public static final String ERR_DREMIO_SCHEMA_FIELDS_MISSING = "Schema fields not found for dataset";
    public static final String LOG_DREMIO_COLUMNS_SUCCESS = "Columns fetched successfully | dataset={}.{}.{} | count={}";
    public static final String LOG_DREMIO_COLUMN_LIST = "Column list: {}";
    public static final String LOG_DREMIO_COLUMNS_ERROR = "Error while fetching columns | dataset={}.{}.{}";
    public static final String ERR_DREMIO_COLUMNS_ERROR_PREFIX = "Error while fetching columns for dataset ";
    public static final String ERR_S3_PATH_EMPTY = "S3 path cannot be null or empty";
    public static final String ERR_FILE_PATH_NULL_OR_EMPTY = "filePath is null or empty";
    public static final String LOG_REPORTSPEC_ENSURE_CRON = "Ensuring cron for ReportSpec: {}";
    public static final String LOG_REPORTSPEC_CRON_NULL = "cronScheduleType is null for report '{}'. Skipping cron generation.";
    public static final String LOG_REPORTSPEC_BUILD_AUTO = "CronScheduleType is SCHEDULE_BUILDER. Building cron automatically for report: {}";
    public static final String LOG_REPORTSPEC_SKIP_AUTO = "CronScheduleType is {}. Skipping automatic cron generation for report: {}";
    public static final String LOG_REPORTSPEC_BUILD_CRON = "Building cron for ReportSpec: {}";
    public static final String LOG_REPORTSPEC_TIME_INVALID = "Invalid time format for report '{}': {}";
    public static final String ERR_TIME_FORMAT_INVALID = "Invalid time format. Expected HH:mm";
    public static final String LOG_REPORTSPEC_TIME_PARSED = "Parsed time for cron -> Hour: {}, Minute: {}";
    public static final String LOG_REPORTSPEC_WEEKLY_DAY_MISSING = "Day of week missing for WEEKLY schedule in report '{}'";
    public static final String ERR_WEEKLY_DAY_REQUIRED = "Day of week required for WEEKLY schedule";
    public static final String LOG_REPORTSPEC_MONTHLY_DAY_MISSING = "Day of month missing for MONTHLY schedule in report '{}'";
    public static final String ERR_MONTHLY_DAY_REQUIRED = "Day of month required for MONTHLY schedule";
    public static final String LOG_REPORTSPEC_FREQ_UNSUPPORTED = "Unsupported frequency type '{}' for report '{}'";
    public static final String ERR_UNSUPPORTED_FREQUENCY_TYPE = "Unsupported frequency type";
    public static final String LOG_REPORTSPEC_CRON_BUILT = "Cron successfully built for report '{}': {}";
    public static final String LOG_REPORTSPEC_CRON_BUILD_FAILED = "Failed to build cron for report '{}': {}";
    public static final String LOG_MANUAL_SYNC_VALIDATION_FAILED = "Manual sync validation failed: {}";
    public static final String LOG_MANUAL_SYNC_RESOURCE_NOT_FOUND = "Manual sync failed - resource not found: {}";
    public static final String LOG_MANUAL_SYNC_IN_PROGRESS = "Manual sync already in progress for collection";
    public static final String LOG_MANUAL_SYNC_FAILED = "Manual sync failed for collection";
    public static final String LOG_SYNC_INDEX_NOT_FOUND = "[SyncScheduler] Index '{}' not found. Creating and syncing collection '{}'.";
    public static final String LOG_SYNC_INDEX_CREATE_FAILED = "[SyncScheduler] Failed to create index '{}'";
    public static final String LOG_SYNC_INDEX_EXISTS = "[SyncScheduler] Index '{}' already exists. Skipping sync.";
    public static final String LOG_SYNC_ERROR = "[SyncScheduler] Error during sync for '{}': {}";
    public static final String LOG_SYNC_NO_MODEL = "[SyncScheduler] No mapped model class found for index '{}'";
    public static final String LOG_SYNC_ID_EXTRACT_FAILED = "Failed to extract ID from {}: {}";
    // ES manual sync logs/errors
    // ES change stream logs
    // Mongo query builder logs/errors
    public static final String LOG_MONGO_BUILD_START = "=== buildQuery START ===";
    public static final String LOG_MONGO_NO_FILTERS = "No filters provided. Returning empty query.";
    public static final String LOG_MONGO_SKIP_INVALID_FILTER = "Skipping invalid filter at index {}";
    public static final String LOG_MONGO_BUILD_BSON_FAILED = "Failed to build BSON for filter {}";
    public static final String LOG_MONGO_INITIAL_CRITERIA = "Initial criteria set: {}";
    public static final String LOG_MONGO_COMBINED_CRITERIA = "Combined criteria after index {} => {}";
    public static final String LOG_MONGO_NO_VALID_FILTERS = "No valid filters generated. Returning empty query.";
    public static final String LOG_MONGO_FINAL_QUERY = "Final Mongo Query => {}";
    public static final String LOG_MONGO_BUILD_END = "=== buildQuery END ===";
    public static final String ERR_MONGO_UNSUPPORTED_OP_STRING = "Unsupported operator for STRING: ";
    public static final String ERR_MONGO_UNSUPPORTED_OP_INTEGER = "Unsupported operator for INTEGER: ";
    public static final String ERR_MONGO_UNSUPPORTED_OP_DECIMAL = "Unsupported operator for DECIMAL: ";
    public static final String ERR_MONGO_UNSUPPORTED_OP_BOOLEAN = "Unsupported operator for BOOLEAN: ";
    public static final String ERR_MONGO_UNSUPPORTED_OP_DATE = "Unsupported operator for DATE: ";
    public static final String ERR_MONGO_UNSUPPORTED_OP_TIME = "Unsupported operator for TIME: ";
    public static final String ERR_MONGO_UNSUPPORTED_OP_DATETIME = "Unsupported operator for DATETIME: ";
    public static final String ERR_MONGO_UNSUPPORTED_FIELD_TYPE = "Unsupported field type: ";
    public static final String LOG_MONGO_PREV_WEEK = "Auto-detected Previous Week => {} to {}";
    public static final String LOG_MONGO_MONTHLY_RANGE = "MONTHLY RANGE => {} to {}";
    public static final String ERR_MONGO_UNSUPPORTED_FREQUENCY_PREFIX = "Unsupported frequency: ";
    public static final String ERR_MONGO_INVALID_WEEK = "Invalid week";
    public static final String ERR_MONGO_UNSUPPORTED_FREQUENCY = "Unsupported frequency";
    public static final String LOG_MONGO_INIT_CLIENT = "Initializing MongoClient for key: MONGO|{}";
    public static final String LOG_MONGO_CLIENT_CREATED = "MongoClient created (NOT closed). Executing async operation...";
    public static final String LOG_MONGO_DB_CONFIG = "databaseConfig..{}";
    public static final String LOG_MONGO_CONNECT_FAILED = "Failed to connect to MongoDB for URI: {} | Error: {}";
    public static final String LOG_MONGO_COLLECTION_NAME = "collectionName.........{}";
    public static final String ERR_MONGO_COLLECTION_REQUIRED = "collectionName cannot be null/blank";
    public static final String ERR_MONGO_DATE_FIELD_UNDEFINED_PREFIX = "Date field not defined for collection: ";
    public static final String ERR_MONGO_DATE_FIELD_NAME_MISSING = "dateFieldName is missing in ReportSpec";
    public static final String ERR_MONGO_PDF_LIMIT_PREFIX = "PDF report exceeds 50,000 record limit. Found: ";
    public static final String ERR_MONGO_XLSX_LIMIT_PREFIX = "Excel report exceeds 1,000,000 record limit. Found: ";
    public static final String MSG_MONGO_CURSOR_FETCHED = "Cursor fetched";
    public static final String MSG_MONGO_CONNECTION_OK = "Connection OK";
    public static final String MSG_MONGO_CONNECTION_FAILED = "Connection Failed";
    public static final String MSG_MONGO_OPERATION_NOT_SUPPORTED = "Operation not supported";
    public static final String MSG_MONGO_REQUEST_FAILED = "Request failed";
    public static final String LOG_MONGO_CURSOR_RETRY = "Mongo cursor failure on attempt {} -> recreating cursor...";
    public static final String ERR_MONGO_NO_MORE_ELEMENTS = "No more elements";
    public static final String ERR_MONGO_REMOVE_NOT_SUPPORTED = "remove() not supported";
    public static final String ERR_MONGO_RETRY_EXHAUSTED_PREFIX = "Mongo operation failed after ";
    public static final String ERR_MONGO_RETRY_EXHAUSTED_SUFFIX = " retry attempts";
    public static final String ERR_MONGO_CURSOR_CLOSED = "Cursor already closed";
    public static final String LOG_PDF_TEMPLATE_NAME = "templateName........{}";
    public static final String LOG_PDF_TEMPLATE_DB = "TemplateConfig loaded from DB: {}";
    public static final String LOG_PDF_TEMPLATE_PROVIDED = "Using provided TemplateConfig: {}";
    public static final String ERR_PDF_GENERATION = "PDF generation error";
    public static final String LOG_PDF_GENERATION_START = "PDF generation started | template={}";
    public static final String LOG_PDF_GENERATION_DONE = "PDF generation completed | template={}";
    public static final String ERR_PDF_TEMPLATE_NOT_FOUND_PREFIX = "TemplateConfig not found for template: ";
    // System configuration helper logs/errors
    public static final String LOG_AES_KEY = "aesKey......{}";
    public static final String LOG_DECRYPT_START = "Decrypt start | product={} | encryptionIndex={}";
    public static final String ERR_AES_KEY_NULL_PREFIX = "AES key is null for index ";
    public static final String LOG_DECRYPT_STORAGE_ACCESS_KEY = "Decrypting storage.accessKeyId";
    public static final String FIELD_STORAGE_ACCESS_KEY = "storage.accessKeyId";
    public static final String LOG_DECRYPT_STORAGE_SECRET_KEY = "Decrypting storage.secretKey";
    public static final String FIELD_STORAGE_SECRET_KEY = "storage.secretKey";
    public static final String LOG_DECRYPT_STORAGE_SFTP_PASSWORD = "Decrypting storage.sftpPassword";
    public static final String FIELD_STORAGE_SFTP_PASSWORD = "storage.sftpPassword";
    public static final String LOG_DECRYPT_MAIL_PASSWORD = "Decrypting mail.password";
    public static final String FIELD_MAIL_PASSWORD = "mail.password";
    public static final String LOG_DECRYPT_DB_URI = "Decrypting db.uri";
    public static final String FIELD_DB_URI = "db.uri";
    public static final String LOG_DECRYPT_DB_KEYSTORE_PASSWORD = "Decrypting db.keystorePassword";
    public static final String FIELD_DB_KEYSTORE_PASSWORD = "db.keystorePassword";
    public static final String LOG_DECRYPT_ROOT_AES_KEY = "Decrypting root.aesKey";
    public static final String FIELD_ROOT_AES_KEY = "root.aesKey";
    public static final String LOG_DECRYPT_COMPLETED = "Decrypt completed successfully | product={}";
    public static final String LOG_DECRYPT_FAILED = "DECRYPT FAILED !!!";
    public static final String LOG_DECRYPT_PRODUCT = "Product        : {}";
    public static final String LOG_DECRYPT_ENCRYPTION_INDEX = "EncryptionIndex: {}";
    public static final String LOG_DECRYPT_CONFIG_SNAPSHOT = "Config snapshot: {}";
    public static final String LOG_DECRYPT_EXCEPTION_TYPE = "Exception type : {}";
    public static final String LOG_DECRYPT_EXCEPTION_MSG = "Exception msg  : {}";
    public static final String LOG_DECRYPT_SKIP_FIELD = "Skipping decryption for field {} - value is not encrypted or invalid";
    public static final String LOG_CONFIG_CHANGE = "Config change detected -> field='{}', old='{}', new='{}'";
    public static final String LOG_CONFIG_NO_CHANGES = "No meaningful configuration changes detected.";
    public static final String LOG_CONFIG_COMPARE_FAILED = "Failed to compare system configuration JSON";
    public static final String LOG_AWS_S3_VALIDATE = "Validating AWS S3 connection | bucket={} | region={}";
    public static final String LOG_AWS_S3_VALIDATE_OK = "AWS S3 validation successful | bucket={}";
    public static final String ERR_COLLECTION_NOT_IN_DB = "Collection does not exist in database";
    public static final String ERR_NO_FIELDS_FOR_COLLECTION = "No fields returned from database for collection";
    public static final String ERR_FIELD_NOT_IN_DB = "Field does not exist in database";
    public static final String ERR_INVALID_FIELD_CONFIG_PREFIX = "Invalid field configuration: ";
    public static final String ERR_INVALID_COLLECTIONS_OBJECT = "Invalid collections object from DB";
    public static final String ERR_INVALID_FIELDS_RESPONSE = "Invalid responseObject format from FIELDS API";
    public static final String LOG_APPLY_DEFAULTS_START = "Starting applyTemplateDefaults | action={}";
    public static final String LOG_APPLY_DEFAULTS_NULL_CONFIG = "SystemConfiguration is NULL. Cannot apply template defaults.";
    public static final String ERR_SYSTEM_CONFIG_NULL = "SystemConfiguration cannot be null";
    public static final String LOG_APPLY_DEFAULTS_PROCESSING = "Processing template defaults for product: {}";
    public static final String LOG_APPLY_DEFAULTS_FINAL_SUBMIT = "Action is FINAL_SUBMIT. Validating report formats.";
    public static final String LOG_APPLY_DEFAULTS_NO_FORMATS = "Validation failed: No report formats enabled for product: {}";
    public static final String ERR_REPORT_FORMAT_REQUIRED = "At least one report format must be enabled";
    public static final String LOG_APPLY_DEFAULTS_SKIP_VALIDATION = "Skipping report format validation. stepsCompleted={}";
    public static final String LOG_APPLY_DEFAULTS_VALID = "Validation successful. Report formats: {}";
    public static final String LOG_APPLY_DEFAULTS_AUTO_SAVE = "Action is AUTO_SAVE. Skipping mandatory report format validation.";
    public static final String LOG_APPLY_DEFAULTS_NO_FORMATS_SKIP = "No report formats found. Skipping template default application for product: {}";
    public static final String LOG_APPLY_DEFAULTS_FORMAT = "Applying defaults for report format: {} | product: {}";
    public static final String LOG_APPLY_DEFAULTS_PDF = "Invoking applyPdfDefaults()";
    public static final String LOG_APPLY_DEFAULTS_XLSX = "Invoking applyXlsxDefaults()";
    public static final String LOG_APPLY_DEFAULTS_NONE = "No defaults required for report format: {}";
    public static final String LOG_APPLY_DEFAULTS_DONE = "Completed applyTemplateDefaults for product: {}";
    // Template defaults
    public static final String DEFAULT_PDF_TEMPLATE_NAME = "DEFAULT_PDF_TEMPLATE";
    public static final String DEFAULT_PDF_TEMPLATE_DESC = "System generated default PDF template";
    public static final String DEFAULT_PAPER_SIZE_A4 = "A4";
    public static final String DEFAULT_ORIENTATION_PORTRAIT = "PORTRAIT";
    public static final String DEFAULT_ORIENTATION_LANDSCAPE = "LANDSCAPE";
    public static final String DEFAULT_FONT_FAMILY = "COURIER";
    public static final String DEFAULT_FONT_FAMILY_HELVETICA = "HELVETICA";
    public static final String DEFAULT_HEADER_TEXT = "Header Text";
    public static final String DEFAULT_FOOTER_TEXT = "RealBoom";
    public static final String DEFAULT_HEADER_BG_COLOR = "#C1E3F6";
    public static final String DEFAULT_BORDER_COLOR = "#A0C8E0";
    public static final String DEFAULT_ROW_STRIP_COLOR = "#E8F5FC";
    public static final String DEFAULT_BORDER_STYLE = "SOLID";
    public static final String DEFAULT_WATERMARK_TEXT = "REALBOOM";
    public static final String DEFAULT_XLSX_TEMPLATE_NAME = "DEFAULT_XLSX_TEMPLATE";
    public static final String DEFAULT_XLSX_TEMPLATE_DESC = "Default XLSX Template";
    public static final String DEFAULT_XLSX_HEADER_BG_COLOR = "#C1E3F6";
    public static final String DEFAULT_XLSX_HEADER_FONT_FAMILY = "COURIER_BOLD";
    public static final String DEFAULT_XLSX_BODY_FONT_FAMILY = "COURIER";
    public static final String DEFAULT_XLSX_SHEET_NAME = "Excel Report";
    public static final String BOOL_TRUE = "true";
    public static final String BOOL_Y = "y";
    public static final String BOOL_YES = "yes";
    public static final String DATE_FORMAT_DD_MM_YYYY = "dd/MM/yyyy";
    public static final String REPORT_LABEL_NAME = "Report Name";
    public static final String REPORT_LABEL_FREQUENCY = "Frequency";
    public static final String REPORT_LABEL_CREATION_DATE = "Report Creation Date";
    public static final String REPORT_LABEL_FOR_DATE = "Report For Date";
    public static final String REPORT_LABEL_FOR_WEEK = "Report For Week";
    public static final String REPORT_LABEL_FOR_MONTH = "Report For Month";
    public static final String REPORT_LABEL_FOR_FORDATE = "For Date";
    public static final String REPORT_LABEL_FOR_TODATE = "To Date";
    public static final String REPORT_LABEL_APPLIED_FILTER = "Applied Filter";
    public static final String REPORT_LABEL_TOTAL_COUNT = "Total Count";
    public static final String REPORT_LABEL_TOTAL_AMOUNT = "Total Amount";
    public static final String REPORT_LABEL_TOTAL_MDR_AMOUNT = "MDR Amount";
    public static final String REPORT_LABEL_TOTAL_NET_AMOUNT = "Net Amount";
    public static final String REPORT_LABEL_TOTAL_GST_AMOUNT = "Gst Amount";
    public static final String REPORT_LABEL_TOTAL_NET_PAYABLE_AMOUNT = "Net Payable Amount";
    public static final String LOG_AUDIT_FAILED = "Audit logging failed";
    public static final String AUDIT_UNKNOWN_USER = "unknown";
    public static final String HEADER_X_FORWARDED_FOR = "X-Forwarded-For";
    public static final String HEADER_X_REAL_IP = "X-Real-IP";
    public static final String LOG_CONCURRENCY_PERMIT_ACQUIRED = "Concurrency permit acquired | report={}";
    public static final String LOG_CONCURRENCY_PERMIT_RELEASED = "Concurrency permit released | report={}";
    public static final String MSG_NO_RECORDS_FOUND = "No records found";
    public static final String MSG_FILE_SIZE_PREFIX = "File size = ";
    public static final String LOG_CRON_NEXT_EXEC = "Computed nextExec={} | windowStart={}";
    public static final String DREMIO_KEY_CHILDREN = "children";
    public static final String DREMIO_KEY_TYPE = "type";
    public static final String DREMIO_KEY_CONTAINER_TYPE = "containerType";
    public static final String DREMIO_KEY_PATH = "path";
    public static final String DREMIO_TYPE_CONTAINER = "CONTAINER";
    public static final String DREMIO_CONTAINER_FOLDER = "FOLDER";
    public static final String DREMIO_KEY_ID = "id";
    public static final String DREMIO_KEY_FIELDS = "fields";
    public static final String DREMIO_KEY_SCHEMA = "schema";
    public static final String DREMIO_KEY_NAME = "name";
    public static final String DREMIO_JDBC_PREFIX = "jdbc:";
    public static final String DREMIO_FLIGHT_SCHEME = "arrow-flight-sql://";
    public static final String ERR_DREMIO_FLIGHT_URL_INVALID_PREFIX = "Invalid Dremio Flight URL: ";
    public static final String ERR_DREMIO_FLIGHT_PORT_INVALID_PREFIX = "Invalid Dremio Flight port: ";
    public static final int DREMIO_TLS_PORT_HTTPS = 443;
    public static final int DREMIO_TLS_PORT_ALT = 32011;
    public static final String LOG_DREMIO_FLIGHT_CLIENT_CREATE = " Creating Dremio FlightClient → {}:{} | tls={}";
    public static final int DREMIO_MAX_INBOUND_BYTES = 128 * 1024 * 1024;
    public static final String ERR_DREMIO_AUTH_FAILED = " Dremio authentication failed";
    // Dremio query builder logs/errors
    public static final String LOG_DREMIO_SKIP_INVALID_FILTER = "Skipping invalid filter at index {}";
    public static final String LOG_DREMIO_BUILD_SQL_FAILED = "Failed to build SQL for filter {}";
    public static final String ERR_UNSUPPORTED_FIELD_TYPE_PREFIX = "Unsupported field type: ";
    public static final String ERR_UNSUPPORTED_STRING_OP_PREFIX = "Unsupported STRING operator: ";
    public static final String ERR_UNSUPPORTED_INTEGER_OP_PREFIX = "Unsupported INTEGER operator: ";
    public static final String ERR_UNSUPPORTED_DECIMAL_OP_PREFIX = "Unsupported DECIMAL operator: ";
    public static final String ERR_UNSUPPORTED_BOOLEAN_OP_PREFIX = "Unsupported BOOLEAN operator: ";
    public static final String ERR_UNSUPPORTED_DATE_OP_PREFIX = "Unsupported DATE operator: ";
    public static final String ERR_UNSUPPORTED_DATETIME_OP_PREFIX = "Unsupported DATETIME operator: ";
    public static final String ERR_UNSUPPORTED_TIME_OP_PREFIX = "Unsupported TIME operator: ";
    // Dremio util constants
    public static final String DREMIO_CORR_PREFIX = "DREMIO-";
    public static final String LOG_DREMIO_TEST_START = "[{}] testConnectionAsync START | op={} | dataset={}";
    public static final String LOG_DREMIO_CONTEXT_READY = "[{}] Context created (client + auth ready)";
    public static final String LOG_DREMIO_DATA_FLOW = "[{}] DATA flow started";
    public static final String LOG_DREMIO_CURSOR_PROBE = "[{}] Cursor created. Probing first row...";
    public static final String LOG_DREMIO_FIRST_BATCH = "[{}] First batch fetched | batchSize={} | columns={} | sampleKeys={}";
    public static final String LOG_DREMIO_FIRST_BATCH_EMPTY = "[{}] First batch fetched but batch is EMPTY";
    public static final String LOG_DREMIO_NO_ROWS = "[{}] No rows returned by iterator (hasNext=false)";
    public static final String MSG_DREMIO_DATA_SUCCESS = "Data fetch successful";
    public static final String MSG_DREMIO_NO_DATA = "No data for given filters";
    public static final String LOG_DREMIO_TEST_FLOW = "[{}] ▶ TEST flow started";
    public static final String LOG_DREMIO_UNSUPPORTED_OP = "[{}] Unsupported op={}";
    public static final String MSG_DREMIO_OP_NOT_SUPPORTED = "Operation not supported";
    public static final String LOG_DREMIO_FLIGHT_ERROR = "[{}] Dremio Flight error";
    public static final String LOG_DREMIO_TEST_END = "[{}] testConnectionAsync END | tookMs={}";
    public static final String SQL_WHERE = "WHERE";
    public static final String SQL_SELECT = "SELECT ";
    public static final String SQL_FROM = " FROM ";
    public static final String SQL_LIMIT = " LIMIT ";
    public static final int DREMIO_DEFAULT_LIMIT = 100000;
    public static final String LOG_DREMIO_SQL = "[{}]  Dremio SQL => {}";
    public static final String LOG_DREMIO_FLIGHTINFO = "[{}] FlightInfo received | tookMs={} | endpoints={} | recordsHint={}";
    public static final String LOG_DREMIO_NO_ENDPOINTS = "[{}] FlightInfo has 0 endpoints → query returned no streams";
    public static final String LOG_DREMIO_ENDPOINT_TICKET = "[{}] Endpoint[{}] ticketPresent={}";
    public static final String LOG_DREMIO_ENDPOINTS_MORE = "[{}] … {} more endpoints";
    public static final String DREMIO_SCHEMA_SWITCH = "switch";
    public static final String DREMIO_DATASET_LATEST = "latest";
    public static final String DREMIO_PART_0000 = "part-0000.parquet";
    public static final String ERR_DREMIO_NO_ENDPOINTS = "FlightInfo has no endpoints";
    public static final String LOG_DREMIO_COUNT_SQL = " Dremio COUNT SQL => {}";
    public static final String LOG_DREMIO_FETCH_CURSOR_START = "[{}] ▶ fetchCursorAsync START | dataset={}";
    public static final String LOG_DREMIO_CONTEXT_CREATED = "[{}] Context created";
    public static final String LOG_DREMIO_CURSOR_READY = "[{}] Cursor ready (ctx will close on cursor.close())";
    public static final String LOG_DREMIO_FETCH_CURSOR_FAILED = "[{}] fetchCursorAsync failed";
    public static final String LOG_DREMIO_FETCH_CURSOR_END = "[{}] fetchCursorAsync END | tookMs={}";
    public static final String LOG_DREMIO_CONN_TEST_START = "[{}] ▶ Dremio connection test started";
    public static final String LOG_DREMIO_CONN_CREATE_CLIENT = "[{}] Creating Dremio FlightClient → {}:{} | tls={}";
    public static final String LOG_DREMIO_CONN_SUCCESS = "[{}] Dremio connection successful";
    public static final String LOG_DREMIO_CONN_FAILED = "[{}] Dremio connection failed";
    public static final String LOG_DREMIO_FETCH_FOLDERS_FAILED = " Failed to fetch folders from Dremio";
    // FileWriterUtilHelper logs
    public static final String LOG_LOGO_PATH = "Logo path = {}";
    public static final String LOG_HEX_CODE = "Hexa code{},{},{}";
    public static final String LOG_RGB_CODE = "rgb (R,G,B)......{},{},{}";
    public static final String LOG_ENTRIES = "entries........{}";
    public static final String LOG_TXN_TYPES = "txnTypes........{}";
    public static final String LOG_STATUS = "status........{}";
    // Validation/user-facing messages
    public static final String DATABASE_PROVIDER_REQUIRED_MSG = "databaseProvider is mandatory";
    public static final String ERR_MONGO_URI_REQUIRED = "MongoDB databaseUri is mandatory";
    public static final String ERR_DREMIO_URI_REQUIRED = "Dremio database URI is mandatory";
    public static final String ERR_DREMIO_USER_PASS_REQUIRED = "Dremio username & password are mandatory";
    public static final String ERR_DREMIO_SOURCE_REQUIRED = "Dremio source is mandatory";
    public static final String ERR_UNSUPPORTED_DATABASE_PROVIDER = "Unsupported database provider: ";
    public static final String ERR_STATS_REQUEST_NULL = "Stats request cannot be null";
    public static final String ERR_NO_REPORT_COUNT_DATA = "No report count data found for today";
    public static final String ERR_NO_ACTIVE_PRODUCTS = "No active products found for today";
    public static final String ERR_DB_ERROR_ACTIVE_PRODUCTS = "Database error while fetching active products";
    public static final String ERR_NO_DELIVERY_CHANNEL_DATA_FOUND = "No delivery channel performance data found";
    public static final String ERR_NO_ANALYTICS_DATA_FOUND = "No analytics data found";
    // Email failure notification
    public static final String FAILURE_EMAIL_SUBJECT_PREFIX = "Report Failed: ";
    public static final String FAILURE_EMAIL_DEFAULT_MSG = "Report execution failed.";
    public static final String FAILURE_CODE_UNKNOWN = "UNKNOWN";
    public static final String CONTENT_TYPE_TEXT_HTML = "text/html";
    // Delivery/Email tracker messages
    public static final String TRACKER_FILE_STORED_S3_PREFIX = "File stored in S3: ";
    public static final String TRACKER_DELIVERED_SFTP = "Delivered to SFTP from S3";
    public static final String TRACKER_EMAIL_SENT_S3 = "Email sent using S3 source";
    // Tracker messages
    public static final String TRACKER_SYSTEM_CONFIG_LOADED = "System configuration loaded";
    public static final String TRACKER_NO_RECORDS_FOUND = "No records found";
    public static final String TRACKER_REPORT_STREAMING_COMPLETED = "Report streaming completed";
    public static final String TRACKER_FILE_SIZE_PREFIX = "File size = ";
    public static final String TRACKER_METADATA_PERSISTED = "Metadata persisted";
    public static final String TRACKER_REPORT_NAME_MANUAL_TRIGGER = "MANUAL_TRIGGER";
    public static final String EXECUTION_TYPE_JOB = "JOB";
    // Response keys
    public static final String KEY_PRESIGNED_URL = "presignedUrl";
    public static final String KEY_PREVIEW_HEADERS = "headers";
    public static final String KEY_PREVIEW_ROWS = "rows";
    public static final String KEY_PREVIEW_FILE_TYPE = "fileType";
    public static final String KEY_PREVIEW_FILE_NAME = "fileName";
    public static final String KEY_PREVIEW_TOTAL_ROWS = "totalRows";
    public static final String KEY_PREVIEW_ROWS_SHOWN = "rowsShown";
    public static final String KEY_PREVIEW_SHEET_NAME = "previewSheet";
    public static final String KEY_PREVIEW_SHEETS = "sheets";
    public static final String KEY_PREVIEW_SHEET_INDEX = "sheetIndex";
    public static final int PREVIEW_MAX_ROWS = 500;
    public static final String MSG_S3_PREVIEW_GENERATED = "Preview generated successfully";
    public static final String ERR_PREVIEW_UNSUPPORTED_FORMAT = "Preview not supported for format: ";
    public static final String ERR_PREVIEW_S3_FAILED = "Failed to generate S3 report preview: ";
    public static final String ERR_REPORT_FORMAT_MISSING = "Report format is missing in metadata";
    public static final String KEY_JOB_ID = "jobId";
    public static final String KEY_METADATA_ID = "metadataId";
    public static final String KEY_STATUS = "status";
    public static final String KEY_MESSAGE = "message";
    public static final String KEY_FAILURE_CODE = "failureCode";
    public static final String KEY_FILE_STATUS = "fileStatus";
    public static final String KEY_DELIVERY_STATUS = "deliveryStatus";
    public static final String KEY_RECORDS_PROCESSED = "recordsProcessed";
    public static final String KEY_TPS = "tps";
    public static final String KEY_FILE_SIZE_BYTES = "fileSizeBytes";
    public static final String KEY_FILE_PATH = "filePath";
    public static final String KEY_FAILURE_REASON = "failureReason";
    public static final String KEY_EXECUTION_START_TIME = "executionStartTime";
    public static final String KEY_EXECUTION_END_TIME = "executionEndTime";
    public static final String KEY_DURATION_MS = "durationMs";
    public static final String KEY_ESTIMATED_TOTAL_RECORDS = "estimatedTotalRecords";
    public static final String KEY_AVG_TPS = "avgTps";
    public static final String KEY_ETA = "eta";
    public static final String KEY_REMAINING_MS = "remainingMs";
    // API base paths
    public static final String API_REPORTS_V1 = "/api/v1/reports";
    public static final String API_HELPER = "/api/v1/reports/helper";
    public static final String API_SYSTEMCONFIG = "/api/v1/reports/system-configuration";
    public static final String API_REPORTSCONFIG = "/api/v1/reports/reports-configuration";
    public static final String API_TEMPLATECONFIG = "/api/v1/reports/template-config";
    public static final String API_CUSTOMFIELD = "/api/v1/reports/custom-field-config";
    public static final String API_AUDITLOG = "/api/v1/reports/audit-log";
    public static final String API_FILES = "/api/v1/reports/files";
    public static final String API_STATS = "/api/v1/reports/stats";
    public static final String API_DASHBOARD = "/api/v1/reports/dashboard";
    public static final String API_MERCHANT_DETAILS = "/api/v1/reports/merchant";
    // API path segments
    public static final String PATH_CREATE = "/create";
    public static final String PATH_UPDATE = "/update";
    public static final String PATH_INQ = "/inq";
    public static final String PATH_GET_ALL = "/getAll";
    public static final String PATH_DELETE = "/delete";
    public static final String PATH_PREVIEW = "/preview";
    public static final String PATH_REPORT_TYPE_FORMATS = "/report-formats";
    public static final String PATH_REPORT_DELETE = "/report/delete";
    public static final String PATH_ROLLBACK_REPORT = "/{reportCode}/rollback/{version}";
    public static final String PATH_ROLLBACK_TEMPLATE = "/templates/{templateId}/rollback/{version}";
    public static final String PATH_ROLLBACK_SYSTEM = "/{productName}/rollback/{version}";
    public static final String PATH_PRODUCTS = "/products/available";
    public static final String PATH_FILTERED_PRODUCTS = "/products/eligible";
    public static final String PATH_TEST_CONNECTION = "/test-mongo-connection";
    public static final String PATH_FETCH_DELIVERY_CHANNELS = "/fetchDeliveryChannels";
    public static final String PATH_FETCH_STORAGE_CHANNELS = "/storage-channels/available";
    public static final String PATH_VALIDATE_STORAGE_MAIL = "/validate-cloud-storage";
    public static final String PATH_RELOAD_CUSTOMFIELDS = "/custom-field-collections/metadata/reload";
    public static final String PATH_UPLOAD = "/upload";
    public static final String PATH_DOWNLOAD = "/download";
    public static final String PATH_DOWNLOAD_REPORT = "/download-report";
    public static final String PATH_TRIGGER_REPORT = "/trigger-report";
    public static final String PATH_TRIGGER_REPORT_ASYNC = "/trigger-report/async";
    public static final String PATH_ETL_REPORT_TRIGGER = "/etl/report-completed";
    public static final String PATH_PREVIEW_REPORT = "/preview-report";
    public static final String PATH_PREVIEW_S3_REPORT = "/preview-s3-report";
    public static final String PATH_JOBS = "/jobs";
    public static final String PATH_JOB_DOWNLOAD = "/jobs/{jobId}/download";
    public static final String PATH_JOB_STATUS = "/jobs/{jobId}";
    public static final String PATH_JOB_CANCEL = "/jobs/{jobId}/cancel";
    public static final String PATH_JOB_REQUEUE = "/jobs/requeue";
    public static final String PATH_AES = "/aes";
    public static final String PATH_MANUAL_SYNC = "/manual-sync";
    public static final String PATH_NESTED_SEARCH = "/nestedsearch/{index}";
    public static final String PATH_GETALL_INDEX = "/getall/{index}";
    public static final String PATH_STATS_COUNT = "/count";
    public static final String PATH_STATS_ACTIVE_PRODUCTS = "/active-products";
    public static final String PATH_STATS_DELIVERY_PERFORMANCE = "/delivery-channel-performance";
    public static final String PATH_STATS_ANALYTICS = "/analytics";
    public static final String PATH_DASHBOARD_RENDER = "/render";
    public static final String PATH_CUSTOMFIELDS_SOURCE_COLLECTIONS = "/source-collections";
    public static final String PATH_CUSTOMFIELDS_FIELDS = "/custom-fields";
    public static final String UAM_INTEGRATION = "/api/v1/reports/uam";
    public static final String LOGIN = "/login";
    public static final String PATH_UAM_GROUPS = "/groups";
    public static final long LARGE_REPORT_ROW_THRESHOLD = 30_000L;

    // HTTP headers
    public static final String HEADER_CORRELATION_ID = "X-Correlation-ID";
    public static final String DOT = ".";
    // Bean names / qualifiers
    public static final String BEAN_REPORTS_DISPATCH_EXECUTOR = "reportsDispatchExecutor";
    public static final String BEAN_REPORTS_GENERATION_EXECUTOR = "reportsGenerationExecutor";
    public static final String BEAN_MERCHANT_REPORT_EXECUTOR = "merchantReportExecutor";
    public static final String BEAN_MONGO_EXECUTOR = "mongoExecutor";
    // Path variable names
    public static final String PATHVAR_REPORT_CODE = "reportCode";
    public static final String PATHVAR_VERSION = "version";
    public static final String PATHVAR_TEMPLATE_ID = "templateId";
    public static final String PATHVAR_JOB_ID = "jobId";
    public static final String PATHVAR_PRODUCT_NAME = "productName";
    // Email templates
    public static final String EMAIL_BODY_DOWNLOAD_TEMPLATE = """
            <html>
              <body style="font-family: Arial, Helvetica, sans-serif; font-size: 14px; color: #333;">
                <p>Hello,</p>
                <p>Your report has been generated successfully.</p>
                <p>
                  <strong>Report Name:</strong> %s
                </p>
                <p>
                  <strong>Download Link:</strong><br/>
                  <a href="%s" target="_blank">%s</a>
                </p>
                <br/>
                <p>
                  Regards,<br/>
                  <strong>RealBoom Report Hub</strong>
                </p>
              </body>
            </html>
            """;
    public static final String EMAIL_BODY_QUEUED_TEMPLATE = """
            <html>
              <body style="font-family: Arial, Helvetica, sans-serif; font-size: 14px; color: #333;">
                <p>Hello,</p>

                <p>Your report request has been successfully submitted and is currently in the queue.</p>

                <p>
                  <strong>Report Name:</strong> %s
                </p>

                <p>
                  Our system is processing your request. Once the report generation is completed,
                  you will receive another email with the download link.
                </p>

                <br/>

                <p>
                  Regards,<br/>
                  <strong>RealBoom Report Hub</strong>
                </p>
              </body>
            </html>
            """;
    public static final String EMAIL_BODY_ATTACHMENT_TEMPLATE = """
            <html>
              <body style="font-family: Arial, Helvetica, sans-serif; font-size: 14px; color: #333;">
                <p>Hello,</p>
                <p>Your report has been generated successfully.</p>
                <p>
                  <strong>Report Name:</strong> %s
                </p>
                <p>
                  The report has been attached to this email for your reference.
                </p>
                <br/>
                <p>
                  Regards,<br/>
                  <strong>RealBoom Report Hub</strong>
                </p>
              </body>
            </html>
            """;
    public static final String EMAIL_BODY_FAILURE_TEMPLATE = """
            <html>
              <body style="font-family: Arial, Helvetica, sans-serif; font-size: 14px; color: #333;">
                <p>Hello,</p>
                <p>Your report request failed.</p>
                <p><strong>Report Name:</strong> %s</p>
                <p><strong>Failure Code:</strong> %s</p>
                <p><strong>Message:</strong> %s</p>
                <br/>
                <p>Regards,<br/><strong>RealBoom Report Hub</strong></p>
              </body>
            </html>
            """;

    public static final String ERR_UNSUPPORTED_EMAIL_PROVIDER = "Unsupported email provider: ";
    public static final String DEFAULT_EMAIL_SUBJECT = "Report Generated";
    public static final String DOWNLOAD_LINK_FILE_NAME = "DOWNLOAD_LINK.txt";
    public static final String DATE_FORMAT_YYYY_MM_DD = "yyyy-MM-dd";
    public static final int INITIAL_ATTEMPT_COUNT = 1;
    public static final int DEFAULT_MAX_RETRIES = 3;
    public static final String DOWNLOAD_MAIL_BODY_TEMPLATE = """
            Hello,

            Your report has been generated successfully.

            Report Name: %s

            Download Link:
            %s

            Regards,
            RealBoom Report Hub
            """;

    public static final String CONTENT_TYPE_TEXT_CSV = "text/csv";
    public static final String CONTENT_TYPE_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final String CONTENT_TYPE_PDF = "application/pdf";
    public static final String CONTENT_TYPE_TEXT_PLAIN = "text/plain";

    public static final String MSG_NO_REPORT_CONFIG_FOUND = "No report configurations found";
    public static final String MSG_SKIP_INACTIVE_SPEC = "Skipping inactive ReportSpec {}";
    public static final String MSG_CRON_CHECK_FAILED = "CRON check failed — skipping execution for {}";
    public static final String MSG_EXECUTION_START = "Starting execution pipeline for report='{}' | product={} | skipCronCheck={}";
    //	public static final String MSG_CRON_CHECK_PASSED = "CRON check passed";
    public static final String MSG_SYSTEM_CONFIG_LOADED = "System configuration loaded";
    public static final String MSG_MONGO_DATA_FETCHED = "Mongo data fetched";
    public static final String MSG_REPORT_GENERATED = "Report generated successfully";
    public static final String MSG_REPORT_DELIVERED = "Report delivered via ";
    public static final String MSG_EXEC_STATS_UPDATED = "Execution stats updated";
    public static final String MSG_EXECUTION_FAILED = "Execution FAILED for '{}'";

    public static final String REPORTS_DISPATCH_EXECUTOR = "reportsDispatchExecutor";

    // ---- Report configuration validation / errors ----
    public static final String ERR_REPORT_CONFIG_ALREADY_EXISTS = "Report configuration already exists for product: ";

    public static final String ERR_REPORT_CONFIG_ID_REQUIRED = "Report configuration ID is required";

    public static final String ERR_UPDATED_CONFIG_NULL = "Updated configuration cannot be null";

    public static final String ERR_REPORT_SPEC_REQUIRED_FOR_UPDATE = "At least one report specification is required for update";

    public static final String ERR_OUTPUT_FILE_NAME_REQUIRED = "outputFileName is required for each ReportSpec";

    public static final String ERR_DUPLICATE_OUTPUT_FILE_NAME = "Duplicate outputFileName detected: ";

    public static final String ERR_UPDATE_REPORT_CONFIG_FAILED = "Failed to update report configuration for product: ";

    public static final String ERR_REPORT_CONFIG_ID_EMPTY = "Report configuration ID must not be null or empty";

    public static final String ERR_REPORT_CONFIG_NOT_FOUND_FOR_ID = "Report Configuration not found for id: ";

    // ---- Delete / fetch errors ----
    public static final String ERR_DB_DELETE_REPORT_CONFIG = "Database error while deleting report configuration";

    public static final String ERR_UNEXPECTED_DELETE_REPORT_CONFIG = "Unexpected error while deleting report configuration";

    public static final String ERR_PAGEABLE_NULL = "Pageable must not be null";

    public static final String ERR_DB_FETCH_REPORT_CONFIGS = "Database error while fetching report configurations";

    public static final String ERR_UNEXPECTED_FETCH_REPORT_CONFIGS = "Unexpected error while fetching report configurations";

    // ---- Product / format ----
    public static final String ERR_PRODUCT_NAME_EMPTY = "Product name must not be null or empty";

    public static final String ERR_DB_FETCH_REPORT_FORMATS = "Database error while fetching report Type and formats for product: ";

    public static final String ERR_UNEXPECTED_FETCH_REPORT_FORMATS = "Unexpected error while fetching report Type and formats for product: ";

    // ---- Rollback ----
    public static final String ERR_REPORT_CODE_EMPTY = "reportCode must not be null or empty";

    public static final String ERR_TARGET_VERSION_INVALID = "targetVersion must be a positive number";

    public static final String ERR_REPORT_CONFIG_NOT_FOUND_FOR_CODE = "Report configuration not found for reportCode: ";

    public static final String ERR_ACTIVE_REPORT_NOT_FOUND = "Active report not found for reportCode: ";

    public static final String ERR_REPORT_HISTORY_NOT_FOUND = "No report history found for reportCode=";

    public static final String ERR_DESERIALIZE_REPORT_SNAPSHOT = "Failed to deserialize report snapshot for reportCode=";

    public static final String MSG_ROLLBACK_TO_VERSION = "Rollback to version ";

    public static final String ERR_REPLACE_REPORTSPEC_FAILED = "Failed to replace ReportSpec during rollback for reportCode: ";

    public static final String ERR_ROLLED_BACK_REPORT_NOT_FOUND = "Rolled back report not found after persistence";

    public static final String ERR_DB_ROLLBACK_REPORT = "Database error while rolling back reportCode=";

    // ---- Delete report spec ----
    public static final String ERR_REPORT_NOT_FOUND = "Report not found: ";

    public static final String ERR_REPORT_ALREADY_DELETED = "Report already deleted";

    public static final String MSG_REPORT_DELETED = "Deleted report";

    // ---- Defaults ----
    public static final int DEFAULT_VERSION = 1;

    public static final String MSG_SEMANTIC_UPDATE = "Semantic update";

    public static final String RETRY_STATUS_ELIGIBLE = "ELIGIBLE";
    public static final String RETRY_STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String RETRY_STATUS_EXHAUSTED = "EXHAUSTED";
    public static final String ERR_METHOD_NOT_FOUND = "Required method not found on class: ";

    public static final String DELIVERY_STATUS_SENT = "SENT";
    public static final String DELIVERY_STATUS_UPLOADED = "UPLOADED";
    public static final String DELIVERY_STATUS_FAILED = "FAILED";
    public static final String DELIVERY_STATUS_UNKNOWN = "UNKNOWN";
    public static final String RESULT_FAILED = "Failed";

    public static final String KEY_LABELS = "labels";
    public static final String KEY_DATA = "data";
    public static final String KEY_NAME = "name";
    public static final String KEY_TYPE = "type";
    public static final String KEY_XAXIS = "xaxis";
    public static final String KEY_CATEGORIES = "categories";
    public static final String CHART_TYPE_AREA = "area";
    public static final String CHART_TYPE_BAR = "bar";
    public static final String RESULT_SUCCESS = "Success";
    public static final String RESULT_FAILURE = "Failed";
    public static final String FORMAT_CSV = "CSV";
    public static final String FORMAT_XLSX = "XLSX";
    public static final String FORMAT_PDF = "PDF";
    public static final String ERR_UNSUPPORTED_GRAPH_NAME = "Unsupported graphName: ";
    public static final String TIME_FORMAT_HH_MM_SS = "HH:mm:ss";
    public static final int TWO_HOUR_MINUTES = 120;
    public static final int DAYS_IN_WEEK = 7;

    public static final int BUCKET_COUNT_24_HOURS = 12;
    public static final int BUCKET_COUNT_7_DAYS = 7;
    public static final int BUCKET_COUNT_MONTH = 4;
    public static final int BUCKET_COUNT_YEAR = 12;

    public static final String FIELD_FILE_GENERATED_DATE = "fileGeneratedDate";

    public static final List<String> SLOT_LABELS_24_HOURS = List.of("00:00", "02:00", "04:00", "06:00", "08:00", "10:00", "12:00", "14:00", "16:00", "18:00", "20:00", "22:00");

    public static final List<String> WEEK_DAYS = List.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");

    public static final List<String> MONTH_WEEKS = List.of("WEEK1", "WEEK2", "WEEK3", "WEEK4");

    public static final List<String> MONTHS = List.of("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");

    // ---------- System / actor ----------
    public static final String ACTOR_SYSTEM = "SYSTEM";

    // ---------- Create / Update ----------
    public static final String ERR_CONFIG_ALREADY_FINALIZED = "Configuration already finalized for product: ";

    public static final String ERR_UPD_ENCRYPTION_INDEX_REQUIRED = "updEncryptionIndex is required for FINAL_SUBMIT";

    public static final String ERR_ENCRYPTION_KEY_MISMATCH = "Encryption key mismatch or corrupted payload";

    public static final String ERR_PROCESS_ENCRYPTED_CONFIG_FAILED = "Failed to process encrypted system configuration";

    public static final String ERR_UPD_ENCRYPTION_INDEX_MANDATORY = "updEncryptionIndex is mandatory for FINAL_SUBMIT";

    public static final String ERR_INVALID_ENCRYPTION_INDEX = "Invalid encryption index provided";

    public static final String ERR_UNABLE_TO_DECRYPT_FIELDS = "Unable to decrypt sensitive fields";

    // ---------- History ----------
    public static final String MSG_AFTER_UPDATE = "After update";

    // ---------- Delete ----------
    public static final String ERR_SYSTEMCONFIG_ALREADY_DELETED = "SystemConfiguration already deleted with ID: ";

    public static final String DELETE_REASON_USER_REQUEST = "User requested deletion";

    public static final String ERR_SYSTEMCONFIG_DELETE_FAILED = "Failed to delete SystemConfiguration";

    // ---------- Fetch ----------

    public static final String ERR_SYSTEMCONFIG_NOT_FOUND_FOR_PRODUCT = "SystemConfiguration not found for productName: ";

    public static final String ERR_PROVIDER_TYPE_EMPTY = "providerType must not be null or empty";

    public static final String ERR_UNSUPPORTED_PROVIDER_TYPE = "Unsupported provider type: ";

    public static final String ERR_REQUEST_OBJECT_NULL = "requestObject cannot be null";

    public static final String ERR_UNSUPPORTED_STORAGE_PROVIDER = "Unsupported storage provider: ";

    public static final String ERR_PRODUCT_AND_VERSION_REQUIRED = "productName and version must be provided";

    public static final String ERR_HISTORY_NOT_FOUND = "History not found for product=";

    public static final String ERR_ACTIVE_SYSTEM_CONFIG_NOT_FOUND = "Active system config not found for ";

    public static final String ERR_ROLLBACK_DESERIALIZE_FAILED = "Failed to deserialize history snapshot for rollback";

    public static final String ERR_ROLLBACK_FAILED = "Failed to rollback system configuration";

    public static final String ERR_MAIL_CONFIG_NULL = "mailConfig cannot be null";

    public static final String ERR_MAIL_PROVIDER_REQUIRED = "Mail provider must be specified";

    public static final String ERR_UNSUPPORTED_MAIL_PROVIDER = "Unsupported mail provider: ";

    public static final String ERR_INVALID_SMTP_CONFIG = "Missing or invalid SMTP configuration fields";

    public static final String ERR_SMTP_CONNECTION_FAILED = "Failed to connect to SMTP server.";
    public static final String MSG_STORAGE_VALIDATION_SUCCESS = "Storage validation successful";

    public static final String MSG_STORAGE_VALIDATION_FAILED = "Storage validation failed";

    public static final String MSG_MAIL_VALIDATION_SUCCESS = "Mail validation successful";

    public static final String MSG_SMTP_TEST_SUBJECT = "SMTP Connection Test";

    public static final String MSG_SMTP_TEST_BODY = "SMTP configuration verified successfully.";
    public static final String KEY_CONNECTION_ACTIVE = "connectionActive";
    public static final String MAIL_SMTP_HOST = "mail.smtp.host";
    public static final String MAIL_SMTP_PORT = "mail.smtp.port";
    public static final String MAIL_SMTP_AUTH = "mail.smtp.auth";
    public static final String MAIL_SMTP_STARTTLS = "mail.smtp.starttls.enable";
    public static final String MAIL_SMTP_SSL = "mail.smtp.ssl.enable";
    public static final String MAIL_SMTP_CONNECTION_TIMEOUT = "mail.smtp.connectiontimeout";
    public static final String MAIL_SMTP_TIMEOUT = "mail.smtp.timeout";
    public static final String MAIL_SMTP_WRITE_TIMEOUT = "mail.smtp.writetimeout";
    public static final String SEPARATOR_EQUALS = "=";
    public static final String SEPARATOR_COMMA = ", ";
    public static final String KEY_VERSION = "version";

    public static final String ERR_INVALID_ENCRYPTION_INDEX_FOR_RESPONSE = "Invalid encryption index provided for response encryption";

    // Generic

    // Fields
    public static final String FIELD_TEMPLATE_NAME = "templateName";
    public static final String FIELD_REPORT_FORMAT = "reportFormat";
    public static final String FIELD_TEMPLATE_ID = "templateId";

    // Errors
    public static final String ERR_TEMPLATE_NULL = "template cannot be null";
    public static final String ERR_TEMPLATE_MANDATORY_FIELDS = "productName, templateName and reportFormat are mandatory";
    public static final String ERR_TEMPLATE_ALREADY_EXISTS = "Template already exists for product=";
    public static final String ERR_TEMPLATE_CREATE_FAILED = "Failed to create template configuration";
    public static final String ERR_TEMPLATE_ID_REQUIRED = "TemplateConfig id must be provided";
    public static final String ERR_TEMPLATE_NOT_FOUND_FOR_ID = "TemplateConfig not found for id=";
    public static final String ERR_TEMPLATE_ALREADY_ARCHIVED = "Template already archived with ID: ";
    public static final String ERR_TEMPLATE_ARCHIVE_FAILED = "Failed to archive TemplateConfig";
    public static final String ERR_TEMPLATE_HISTORY_NOT_FOUND = "No template history found for version: ";
    public static final String ERR_TEMPLATE_ROLLBACK_DESERIALIZE_FAILED = "Failed to deserialize template snapshot for rollback";

    // Messages
    public static final String MSG_TEMPLATE_SEMANTIC_CHANGE = "Changes detected that will affect the generated output";

    // Pagination
    public static final String NO_TEMPLATECONFIG_RECORDS_FOUND = "NO_TEMPLATECONFIG_RECORDS_FOUND";

    public static final int UNIREST_CONNECT_TIMEOUT_MS = 15000;
    public static final int UNIREST_READ_TIMEOUT_MS = 60000;

    // ------------------------------------------------------------------
    // Mailgun multipart form fields
    // ------------------------------------------------------------------
    public static final String FIELD_FROM = "from";
    public static final String FIELD_TO = "to";
    public static final String FIELD_CC = "cc";
    public static final String FIELD_SUBJECT = "subject";
    public static final String FIELD_TEXT = "text";
    public static final String FIELD_ATTACHMENT = "attachment";

    // ------------------------------------------------------------------
    // Default mail content
    // ------------------------------------------------------------------
    public static final String DEFAULT_MAIL_TEXT = "Please find the attached file.";

    // ------------------------------------------------------------------
    // Async execution configuration
    // ------------------------------------------------------------------
    public static final long ASYNC_TIMEOUT_DURATION = 2L;

    // ------------------------------------------------------------------
    // Validation / error messages
    // ------------------------------------------------------------------
    public static final String ERROR_PRODUCT_NULL = "productName cannot be null";
    public static final String ERROR_BUILD_REQUEST = "Failed to build Mailgun request";

    // ------------------------------------------------------------------
    // Mailgun failure message parts (used while throwing exception)
    // ------------------------------------------------------------------
    public static final String MAILGUN_FAILURE_PREFIX = "Mailgun failed with status ";
    public static final String MAILGUN_FAILURE_BODY_SEPARATOR = " body: ";

    // ------------------------------------------------------------------
    // Log message templates
    // ------------------------------------------------------------------
    public static final String LOG_UNIREST_TIMEOUT_CONFIGURED = "Unirest timeouts configured: connect=15s, read=60s";

    public static final String LOG_BUILDING_REQUEST = "Building Mailgun request for product: {}, subject: {}";

    public static final String LOG_SCHEDULING_EMAIL = "Scheduling Mailgun email with byte[] attachment for product: {}";

    public static final String LOG_SEND_NO_ATTACHMENT_FAILED = "Failed to send email (no attachment) for product {}: {}";

    public static final String LOG_ATTACHMENT_EMPTY = "Attachment bytes empty for product {} — sending without attachment";

    public static final String LOG_SEND_EMAIL_FAILED = "Failed to send email for product {}: {}";

    public static final String LOG_ASYNC_ERROR = "Error in async email send for product {}: {}";

    // ======================= S3 / CLOUD =======================

    // Validation
    public static final String ERR_FILE_NAME_NULL = "fileName cannot be null";
    public static final String ERR_PRODUCT_NAME_NULL = "productName cannot be null";
    public static final String ERR_FILE_FUTURE_NULL = "fileFuture cannot be null";
    public static final String ERR_FILE_BYTES_EMPTY = "File bytes are empty";

    // S3 configuration
    public static final int S3_CONNECTION_TIMEOUT_MS = 30000;
    public static final int S3_SOCKET_TIMEOUT_MS = 1200000;
    public static final int S3_REQUEST_TIMEOUT_MS = 60000;
    public static final int S3_MAX_CONNECTIONS = 200;

    // Paths / URL
    public static final String PATH_SEPARATOR = "/";
    public static final String HTTP_PREFIX = "http";

    // Buffer
    public static final int S3_BUFFER_SIZE = 8192;

    // Errors
    public static final String S3_CONFIG_NOT_FOUND_PREFIX = "Configuration for product ";
    public static final String S3_CONFIG_NOT_FOUND_SUFFIX = " not found.";
    public static final String ERR_NO_VALID_S3_INFO_PREFIX = "No valid S3 storage info found for product: ";
    public static final String ERR_FILE_PATH_EMPTY = "File path is empty";
    public static final String ERR_INVALID_FILE_URL_PREFIX = "Invalid file URL format: ";
    public static final String ERR_S3_PATH_NULL = "S3 path cannot be null";
    public static final String ERR_S3_URL_INVALID_PREFIX = "Invalid S3 URL: ";
    public static final String CONTENT_TYPE_OCTET_STREAM = "application/octet-stream";

    // Logs
    public static final String LOG_FETCHING_FILE_STORAGE_INFO = "Fetching FileStorageInfo for fileconf: {}";
    public static final String LOG_INITIALIZING_S3_CLIENT = "Initializing AWS S3 client for product: {}";
    public static final String LOG_S3_CLIENT_INIT_SUCCESS = "AWS S3 client initialized successfully for region: {}";
    public static final String LOG_UPLOADING_FILE = "Uploading file to S3: bucket={} path={}";
    public static final String LOG_UPLOAD_COMPLETE = "Upload complete for file: {} -> {}";
    public static final String LOG_UPLOAD_FAILED = "Failed to upload file {} for product {}: {}";
    public static final String LOG_FETCHING_FILE = "Fetching file from S3. filePath={}, productName={}";
    public static final String LOG_NO_FILE_STORAGE_INFO = "No FileStorageInfo found for product: {}";
    public static final String LOG_FILE_NOT_FOUND = "File not found in S3: bucket={}, key={}";
    public static final String LOG_FILE_DOWNLOADED = "File successfully downloaded from S3: bucket={}, key={}";
    public static final String LOG_DOWNLOAD_FAILED = "Error while downloading file from S3: {}";
    public static final String LOG_S3_STREAMING_FILE = "Streaming file from S3 | bucket={} | key={}";
    public static final String S3_POOL_KEY_PREFIX = "S3|";
    public static final String S3_POOL_KEY_SEPARATOR = "|";

    // Extensions (if not already present)
    public static final String PDF_EXTENSION = ".pdf";

    // ======================= SFTP =======================

    // Validation messages
    public static final String ERR_FILENAME_REQUIRED = "fileName must be provided";
    public static final String ERR_PRODUCTNAME_REQUIRED = "productName must be provided";
    public static final String ERR_SFTP_STORAGE_NOT_FOUND_PREFIX = "No SFTP configuration found for product: ";
    public static final String ERR_SFTP_STORAGE_INFO_NOT_FOUND_PREFIX = "SFTP storage info not found for product: ";

    // SFTP exceptions
    public static final String ERR_SFTP_ACCESS_FILE_PREFIX = "Failed to access file or directory on SFTP: ";
    public static final String ERR_SFTP_CONNECT_PREFIX = "Failed to connect to SFTP server for product: ";
    public static final String ERR_SFTP_IO_ERROR_PREFIX = "I/O error while downloading SFTP file: ";

    // Upload errors
    public static final String ERR_SFTP_UPLOAD_FAILED = "SFTP upload failed";

    // Logs
    public static final String LOG_SFTP_DOWNLOAD_START = "🔹 Starting SFTP file download | Product: {} | File: {}";

    public static final String LOG_SFTP_STORAGE_INFO = "Retrieved FileStorageInfo for product {} -> host: {}, port: {}, user: {}, remoteDir: {}";

    public static final String LOG_SFTP_DOWNLOAD_SUCCESS = "File '{}' downloaded successfully | Size: {} bytes";

    public static final String LOG_SFTP_UPLOAD_START = "Uploading to SFTP started for file: {}";

    public static final String LOG_SFTP_UPLOAD_SUCCESS = "File uploaded successfully to SFTP: {}";

    public static final String LOG_SFTP_UPLOAD_END = "Uploading to SFTP ended for file: {}";
    public static final String SFTP_POOL_KEY_PREFIX = "SFTP-JSCH|";
    public static final String LOG_SFTP_POOL_CREATE = "Creating pooled JSch for product {}";
    public static final String LOG_SFTP_FILEINFO_FETCH = "Fetching SFTP FileStorageInfo for fileInfo: {}";

    // SFTP misc
    public static final int SFTP_BUFFER_SIZE = 4096;

    // ================= SMTP (NEW – REQUIRED) =================

    // Property keys
    public static final String SMTP_TRANSPORT_PROTOCOL_KEY = "mail.transport.protocol";
    public static final String SMTP_TRANSPORT_PROTOCOL_VALUE = "smtp";
    public static final String SMTP_AUTH_KEY = "mail.smtp.auth";
    public static final String SMTP_STARTTLS_ENABLE_KEY = "mail.smtp.starttls.enable";
    public static final String SMTP_STARTTLS_REQUIRED_KEY = "mail.smtp.starttls.required";
    public static final String SMTP_SSL_ENABLE_KEY = "mail.smtp.ssl.enable";
    public static final String SMTP_SSL_TRUST_KEY = "mail.smtp.ssl.trust";
    public static final String SMTP_CONNECTION_TIMEOUT_KEY = "mail.smtp.connectiontimeout";
    public static final String SMTP_TIMEOUT_KEY = "mail.smtp.timeout";
    public static final String SMTP_WRITE_TIMEOUT_KEY = "mail.smtp.writetimeout";
    public static final String SMTP_DEBUG_KEY = "mail.debug";

    // Values
    public static final String TRUE = "true";
    public static final String FALSE = "false";
    public static final String SMTP_TIMEOUT_10_SEC = "10000";

    // Encoding / charset

    // Validation errors
    public static final String ERROR_FILE_FUTURE_NULL = "fileFuture cannot be null";
    public static final String ERROR_FILENAME_NULL = "filename cannot be null";
    public static final String ERROR_NO_TO_RECIPIENTS = "No valid TO recipients provided";
    public static final String ERROR_FROM_EMAIL_MISSING = "From email is missing";

    // Filenames / regex
    public static final String DEFAULT_ATTACHMENT_NAME = "attachment.bin";
    public static final String FILENAME_CONTROL_CHARS_REGEX = "[\\p{Cntrl}&&[^\\r\\n\\t]]";
    public static final String MULTIPLE_SPACES_REGEX = "\\s+";
    public static final String SINGLE_SPACE = " ";

    // Content types
    public static final String CONTENT_TYPE_TEXT_CSV_UTF8 = "text/csv; charset=UTF-8";
    public static final String CONTENT_TYPE_TEXT_PLAIN_UTF8 = "text/plain; charset=UTF-8";
    public static final String TXT_EXTENSION = ".txt";

    // Logs
    public static final String LOG_SMTP_SENT = "SMTP Email sent | product={} | subject='{}' | file='{}' | size={}B";
    public static final String LOG_SMTP_AUTH_BLOCKED = "SMTP AUTH BLOCKED for product {}. Backing off.";
    public static final String LOG_SMTP_SEND_FAILED = "Async SMTP email send failed for product {}";

    // ================= XLSX / SUMMARY AGGREGATOR =================

    // ISO / field mappings
    public static final String FIELD_D0139 = "d0139";
    public static final String FIELD_D0136 = "d0136";
    public static final String FIELD_D0134 = "d0134";
    public static final String FIELD_D004 = "d004";

    // Numeric defaults
    public static final long ZERO_LONG = 0L;
    public static final int SERIAL_START = 1;

    // BigDecimal constants
    public static final java.math.BigDecimal BIGDECIMAL_ZERO = java.math.BigDecimal.ZERO;

    // ================= XLSX / SUMMARY STATS =================

    // Field names
    public static final String FIELD_AMOUNT = "amount";
    public static final String FIELD_STATUS = "status";

    // Status values
    public static final String STATUS_APPROVED = "APPROVED";

    // Defaults
    public static final String ZERO_STRING = "0";

    // ================= XLSX – DETAILED SUMMARY =================

    // Sheet name
    public static final String SHEET_DETAILED_SUMMARY = "Detailed Summary";

    // Headers
    public static final String HEADER_SNO = "S.No";
    public static final String HEADER_NETWORK = "Network";
    public static final String HEADER_DEVICE_CHANNEL = "Device Channel";
    public static final String HEADER_ACQUIRING_TYPE = "Acquiring Type";
    public static final String HEADER_SETTLEMENT_TYPE = "Settlement Type";
    public static final String HEADER_TXN_TYPE = "Txn Type";
    public static final String HEADER_APPROVED_COUNT = "Approved Count";
    public static final String HEADER_APPROVED_AMOUNT = "Approved Amount";
    public static final String HEADER_FAILED_COUNT = "Failed Count";
    public static final String HEADER_FAILED_AMOUNT = "Failed Amount";
    public static final String HEADER_TOTAL_COUNT = "Total Count";
    public static final String HEADER_TOTAL_AMOUNT = "Total Amount";

    // Header positioning
    public static final int HEADER_NEXT_ROW_INDEX = 1;

    // Field mappings
    public static final String FIELD_D0140 = "d0140";
    public static final String FIELD_D0181 = "d0181";
    public static final String FIELD_D0222 = "d0222";

    // Common chars
    public static final char UNDERSCORE_CHAR = '_';
    public static final char SPACE_CHAR = ' ';
    // ================= XLSX – GENERAL REPORT =================

    // Sheet names
    public static final String DEFAULT_GENERAL_REPORT_SHEET = "General Report";
    public static final String SUMMARY_SHEET_NAME = "Summary";

    // Summary layout
    public static final int SUMMARY_START_ROW = 2;

    // Masking
    public static final String MASKED_VALUE = "***MASKED***";

    // Logging
    public static final String LOG_GENERAL_XLSX_START = "=== Starting buildGeneralSheetStreaming ===";

    public static final String LOG_GENERAL_XLSX_END = "=== Completed buildGeneralSheetStreaming ===";

    public static final String LOG_HEADERS_KEYS_RESOLVED = "Resolved headers count={} keys count={}";

    public static final String LOG_SAMPLE_RECORD_KEYS = "Sample record keys={}";

    public static final String LOG_AMOUNT_PARSE_FAILED = "Amount parse failed for key={} value={}";

    public static final String LOG_SUMMARY_META = "Writing summary meta: totalCount={} totalAmount={}";

    public static final String LOG_CURSOR_DROPPED = " Mongo cursor dropped: {}";

    // ================= XLSX – GENERIC GENERATION =================

    // Validation
    public static final String ERR_DOCS_ITERATOR_NULL = "docs iterator cannot be null";

    public static final String ERR_TEMPLATE_OR_SPEC_REQUIRED = "Either TemplateConfig or ReportSpec must be provided";

    // Logging
    public static final String LOG_XLSX_GEN_STARTED = "XLSX generation started | template={}";

    public static final String LOG_TEMPLATE_LOADED_FROM_DB = "TemplateConfig loaded from DB: {}";

    public static final String LOG_XLSX_GEN_STARTING = "Starting XLSX generation...";

    public static final String LOG_XLSX_SHEET_BUILD_FAILED = " XLSX sheet-writing failed";

    public static final String LOG_XLSX_GEN_SUCCESS = " XLSX generated successfully: size={} KB";

    public static final String LOG_XLSX_GEN_FAILED = " XLSX generation failed";

    public static final String LOG_XLSX_CLOSE_FAILED = "Failed to close SXSSFWorkbook cleanly";

    // Errors
    public static final String ERR_TEMPLATE_NOT_FOUND_PREFIX = "TemplateConfig not found for template: ";

    public static final String ERR_XLSX_SHEET_BUILD_FAILED = "Failed while building XLSX sheets";

    public static final String ERR_XLSX_GEN_FAILED = "Failed to generate XLSX file";

    // Mongo / fields
    public static final String FIELD_TEMPLATE_CODE = "templateCode";

    // SXSSF / buffer sizes
    public static final int SXSSF_ROW_ACCESS_WINDOW = 1_000_000;
    public static final int XLSX_INITIAL_BUFFER_SIZE = 16 * 1024 * 1024;

    // Math / units
    public static final int KB_DIVISOR = 1024;
    // ================= XLSX – GENERIC BODY =================

    // Sheet names
    public static final String SHEET_GENERIC_DATA = "Generic Data";

    // Freeze pane
    public static final int FREEZE_HEADER_ROW_INDEX = 1;

    // Student fallback headers
    public static final String[] STUDENT_HEADERS = {"Student Name", "Class", "Age", "Grade", "Join Date"};

    // Student sample data
    public static final int STUDENT_SAMPLE_ROW_COUNT = 10;

    public static final String STUDENT_NAME_PREFIX = "Student ";

    public static final String[] STUDENT_CLASSES = {"Class A", "Class B", "Class C", "Class D"};

    public static final String[] STUDENT_GRADES = {"A", "B", "C", "D"};

    // Student columns
    public static final int STUDENT_COL_NAME = 0;
    public static final int STUDENT_COL_CLASS = 1;
    public static final int STUDENT_COL_AGE = 2;
    public static final int STUDENT_COL_GRADE = 3;
    public static final int STUDENT_COL_JOIN_DATE = 4;

    // Student age logic
    public static final int STUDENT_MIN_AGE = 10;
    public static final int STUDENT_AGE_RANGE = 9;

    // Join date logic
    public static final int STUDENT_JOIN_DAYS_RANGE = 30;
    // ================= XLSX – STYLE BUILDER =================

    // Default font sizes
    public static final short DEFAULT_HEADER_FONT_SIZE = 12;
    public static final short DEFAULT_BODY_FONT_SIZE = 11;

    // Date / time formats (lowercase as required by Excel)
    public static final String DATE_FORMAT_YYYY_MM_DD_LOWER = "yyyy-mm-dd";
    public static final String DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS_LOWER = "yyyy-mm-dd hh:mm:ss";

    // Money format
    public static final String MONEY_FORMAT = "#,##0.00";

    // Logs
    public static final String LOG_INVALID_HEADER_BG_COLOR = "Invalid XLS header BG color '{}', skipping style";

    // ================= XLSX – SUMMARY DATA SHEET =================

    // Sheet names
    public static final String SUMMARY_REPORT_SHEET = "Summary Report";

    // Logs – start / end
    public static final String LOG_SUMMARY_SHEET_BUILD_START = "Building Summary Data Sheet | report={} | totalCount={} | totalAmount={}";

    public static final String LOG_SUMMARY_SHEET_BUILD_SUCCESS = "Summary Data Sheet built successfully | rowsWritten={} | totalDuration={} ms";

    // Logs – meta block
    public static final String LOG_SUMMARY_META_START_ROW = "Writing summary meta block | startRow={}";

    public static final String LOG_SUMMARY_META_WRITTEN = "Summary meta block written | nextRow={}";

    public static final String LOG_SUMMARY_META_SKIPPED = "Summary meta block skipped (cfg.showSummary=false)";

    // Logs – header
    public static final String LOG_SUMMARY_HEADER_WRITING = "Writing summary header | columns={}";

    // Logs – aggregation
    public static final String LOG_SUMMARY_AGG_COMPLETED = "Summary aggregation completed | groups={} | duration={} ms";

    // Logs – rows
    public static final String LOG_SUMMARY_ROWS_WRITING = "Writing summary rows | startRow={}";

    // ================= XLSX – SUMMARY HEADER =================

    public static final String SUFFIX_COUNT = " Count";
    public static final String SUFFIX_AMOUNT = " Amount";

    public static final String SPACE = " ";

    public static final String REGEX_UNDERSCORE = "_";

    // ================= SUMMARY META =================

    // Date formats
//	public static final String DATE_FORMAT_DD_MM_YYYY = "dd/MM/yyyy";

    // Numeric helpers
    public static final int ONE_INT = 1;
    public static final long ONE_LONG = 1L;

    // Strings
    public static final String SPACE_DASH_SPACE = " - ";

    // Labels
    public static final String LABEL_REPORT_NAME = "Report Name";
    public static final String LABEL_FREQUENCY = "Frequency";
    public static final String LABEL_REPORT_TYPE = "Report Type";
    public static final String LABEL_REPORT_CREATION_DATE = "Report Creation Date";

    public static final String LABEL_TOTAL_COUNT = "Total Count";
    public static final String LABEL_TOTAL_AMOUNT = "Total Amount";

    public static final String LABEL_REPORT_FOR_DATE = "Report For Date";
    public static final String LABEL_REPORT_FOR_WEEK = "Report For Week";
    public static final String LABEL_REPORT_FOR_MONTH = "Report For Month";

    public static final String LABEL_FROM_DATE = "From Date";
    public static final String LABEL_TO_DATE = "To Date";

    // ================= XLSX UTIL =================

    // Strings
    public static final String EMPTY_STRING = "";
    public static final String AT_SYMBOL = "@";
    public static final String MASK_STARS = "******";

    // Regex – PAN
    public static final String REGEX_PAN = "\\d{12,19}";
    public static final String REGEX_PAN_REPLACE = "(\\d{6})\\d+(\\d{4})";
    public static final String PAN_MASK_PATTERN = "$1******$2";

    // Numbers
    public static final int ZERO_INT = 0;
    public static final int TWO_INT = 2;

    // Logs – headers
    public static final String LOG_RESOLVE_HEADERS_START = "=== resolveHeaders START ===";
    public static final String LOG_RESOLVE_HEADERS_END = "=== resolveHeaders END ===";
    public static final String LOG_REPORT_SPEC_NULL_HEADERS = "ReportSpec is NULL → Returning only S.NO";

    public static final String LOG_CUSTOM_HEADERS_PRESENT = "CustomizedHeaderColumns Present: {}";

    public static final String LOG_DEFAULT_HEADERS_PRESENT = "HeaderColumns Present: {}";

    public static final String LOG_USING_CUSTOM_HEADERS = "Using CUSTOMIZED HEADER COLUMNS:";

    public static final String LOG_HEADER_KEY_VALUE = " → Key = {}, Label = {}";

    public static final String LOG_HEADER_VALUE = " → Header = {}";

    public static final String LOG_FINAL_HEADERS_CUSTOM = "Final Headers (Customized) => {}";

    public static final String LOG_FINAL_HEADERS_DEFAULT = "Final Headers (Default) => {}";

    // Logs – data keys
    public static final String LOG_RESOLVE_DATA_KEYS_START = "=== resolveDataKeys START ===";

    public static final String LOG_RESOLVE_DATA_KEYS_END = "=== resolveDataKeys END ===";

    public static final String LOG_REPORT_SPEC_NULL_KEYS = "ReportSpec is NULL → Returning only S.NO";

    public static final String LOG_USING_CUSTOM_KEYS = "Using CUSTOMIZED DATA KEYS (actual JSON field keys):";

    public static final String LOG_USING_DEFAULT_KEYS = "Using DEFAULT DATA KEYS:";

    public static final String LOG_KEY_ADDED = " → Key Added = {}";

    public static final String LOG_FINAL_KEYS_CUSTOM = "Final Data Keys (Customized) => {}";

    public static final String LOG_FINAL_KEYS_DEFAULT = "Final Data Keys (Default) => {}";
    public static final String LOG_USING_DEFAULT_HEADERS = "Using DEFAULT HEADER COLUMNS:";


    // Detailed summary headers
    public static final String[] DETAILED_SUMMARY_HEADERS = {"S.NO", "NETWORK", "DEVICE CHANNEL", "ACQUIRING TYPE", "SETTLEMENT TYPE", "TRANSACTION TYPE", "APPROVED COUNT", "APPROVED AMOUNT", "FAILED COUNT", "FAILED AMOUNT", "TOTAL COUNT", "TOTAL AMOUNT"};

    public static final String REPORT_CONFIG = "report:config:";
    public static final String REPORT_PREVIEW = "report:preview:";
    public static final String REPORT_AI = "report:ai:";
    public static final String REPORT_LOCK = "report:lock:";

    public static final int HEADER_FONT_SIZE = 12;
    public static final int BODY_FONT_SIZE = 10;
    public static final String FONT_FAMILY = FontFactory.HELVETICA;
    public static final String HEADER_BG_COLOR = "#EAEAEA";
    public static final String BORDER_COLOR = "#000000";
    public static final String ROW_STRIP_COLOR = "#F9F9F9";
    public static final String ERR_INPUT_STREAM_NULL = "Input Stream Null";


    public static final String AWS_DOMAIN = "amazonaws.com/";
    public static final String DOUBLE_QUOTE = "\"";

    // ---- Messages ----
    public static final String INVALID_S3_FILE_PATH = "Invalid S3 file path";
    public static final String URL_GENERATED = "URL generated";

    public static final String SERIAL_NO = "S.No";
    public static final String NETWORK = "Network";
    public static final String AMOUNT_HEADER = " Amount";
    public static final String COUNT_HEADER = " Count";
    public static final String TOTAL_HEADER = "Total";
    public static final String ERR_SWITCH_SUMMARY_CSV_GENERATION_FAILED = "Failed to generate Switch Summary CSV";
    public static final String FIELD_TXN_TYPE = "d0136";
    public static final String FIELD_TXN_STATUS = "d0134";
    public static final String FIELD_NETWORK = "d0139";
    public static final String FIELD_TXN_AMOUNT = "d004";
    public static final String NETWORK_PREFIX_VISA  = "VISA";
    public static final String NETWORK_PREFIX_MC    = "MC";
    public static final String NETWORK_PREFIX_RUPAY = "RUPAY";
    public static final String NETWORK_PREFIX_UPI   = "UPI";

    public static final String PRODUCTNAME = "productName";
    public static final String FILE_NAME = "fileName";
    public static final String AUDIT_START_TIME = "auditRequestStartTimeNs";
    public static final String ERR_AUDIT_LOG_ID_EMPTY = "Audit Log ID must not be null or empty";
    public static final String ERR_AUDIT_LOG_NOT_FOUND_FOR_ID = "Audit Log not found for id: ";
    public static final String AUDIT_LOG_ID_REQUIRED = "Audit Log id is required";
    public static final String JOB_LOG_ID_REQUIRED = "Job Log id is required";
    public static final String ERR_JOB_LOG_ID_EMPTY = "Job Log ID must not be null or empty";
    public static final String ERR_JOB_LOG_NOT_FOUND_FOR_ID = "Job Log not found for id: ";
    public static final String JOB_LOG_FETCH_SUCCESS = "Job Log fetched successfully";

    private ReportsConstants() {
    }
}
