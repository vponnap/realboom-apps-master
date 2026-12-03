/**
 * Endpoints of Rider_ReportService, relative to the reports base URL (`<gateway>/api/v1/reports`, see
 * PostService.getBaseUrl). The original app called `/api/reports/v1/<rest>`; the platform contract is
 * `/api/v1/reports/<rest>` with the same suffixes, methods and payloads. The names are the original ones.
 * The original login and token-refresh endpoints are not carried over (Rider_Web owns the session).
 * The `@search/<model>` values are lists of the platform's search service (see service/reports-search.constants.ts), not of
 * the report service. `PRETOKENIZE_AES` was `/api/helper/aes` (outside the reports prefix): its path under the reports service is a
 * proposal, see docs/BACKEND_INTEGRATION.md.
 */
export enum APIPath {
  REPORTS_CONFIGURATION_CRE = '/reports-configuration/create',
  REPORTS_CONFIGURATION_INQ = '/reports-configuration/inq',
  REPORTS_CONFIGURATION_UPD = '/reports-configuration/update',
  REPORTS_CONFIGURATION_DELETE = '/reports-configuration/delete',
  REPORTS_CONFIGURATION_GETALL = '@search/report-configuration',
  REPORTS_CONFIGURATION_SEARCH = '@search/report-configuration',
  REPORTS_CONFIGURATION_REPORTFORMATS = '/reports-configuration/report-formats',

  SYSTEM_CONFIGURATION_CRE = '/system-configuration/create',
  SYSTEM_CONFIGURATION_INQ = '/system-configuration/inq',
  SYSTEM_CONFIGURATION_UPD = '/system-configuration/update',
  SYSTEM_CONFIGURATION_DELETE = '/system-configuration/delete',
  SYSTEM_CONFIGURATION_GETALL = '@search/report-system-config',
  SYSTEM_CONFIGURATION_SEARCH = '@search/report-system-config',
  SYSTEM_FILTERED_PRODUCTNAMES = '/system-configuration/products/eligible',
  SYSTEM_PRODUCTNAMES = '/system-configuration/products/available',

  REPORTS_DOWNLOAD = '/download-report',
  REPORTS_GETALL = '@search/report',
  REPORTS_SEARCH = '@search/report',

  FILE_UPLOAD = '/files/upload',
  MONGO_TESTCONNECTION = '/system-configuration/test-mongo-connection',
  // MONGO_STATUS = "/system-configuration/testConnection",
  DASHBOARD_LIVE_METRICS_FEED = '',
  DASHBOARD_LIVERMETRICS = '/stats/count',
  DASHBOARD_ANALYTICS = '/stats/analytics',
  DASHBOARD_ACTIVE_PRODUCTS = '/stats/active-products',
  DASHBOARD_DELIVERY_CHANNEL_PERFORMANCE = '/stats/delivery-channel-performance',

  REPORT_CUSTOMFIELDS_CRE = '/custom-field-config/create',
  REPORT_CUSTOMFIELDS_UPD = '/custom-field-config/update',
  REPORT_CUSTOMFIELDS_INQ = '/custom-field-config/inq',
  REPORT_CUSTOMFIELDS_DELETE = '/custom-field-config/delete',
  REPORTS_CUSTOMFIELDS_GETALL = '@search/report-custom-field',
  REPORTS_CUSTOMFIELDS_SEARCH = '@search/report-custom-field',

  FETCH_MERCHANT_DETAILS = "/merchant/fetch",
  MERCHANT_DETAILS_GETALL = '@search/report-merchant',
  MERCHANT_DETAILS_SEARCH = '@search/report-merchant',

  CUSTOMIZED_COLLLECTIONS = '/custom-field-config/source-collections',
  CUSTOMIZED_FIELDS = '/custom-field-config/custom-fields',
  SYSTEM_CONFIG_TESTCONNECTION = '/system-configuration/validate-cloud-storage',

  REPORTS_TEMPLATE_CONFIGURATION_CRE = '/template-config/create',
  REPORTS_TEMPLATE_CONFIGURATION_INQ = '/template-config/inq',
  REPORTS_TEMPLATE_CONFIGURATION_UPD = '/template-config/update',
  REPORTS_TEMPLATE_CONFIGURATION_PREVIEW = '/template-config/preview',
  REPORTS_TEMPLATE_CONFIGURATION_DELETE = '/template-config/delete',
  REPORTS_TEMPLATE_CONFIGURATION_GETALL = '@search/report-template',
  REPORTS_TEMPLATE_CONFIGURATION_SEARCH = '@search/report-template',

  /** HTML report templates: the existing create/update/delete refuse them (TEMPLATE_KIND_MISMATCH); read stays on /inq. */
  REPORTS_HTML_TEMPLATE_CREATE = '/template-config/html/create',
  REPORTS_HTML_TEMPLATE_UPDATE = '/template-config/html/update',
  REPORTS_HTML_TEMPLATE_DELETE = '/template-config/html/delete',
  REPORTS_HTML_TEMPLATE_PREVIEW = '/template-config/html/preview',
  REPORTS_HTML_TEMPLATE_STARTER = '/template-config/html/starter',

  REPORT_PREVIEW = '/preview-report',
  RELOAD_CUSTOMIZEDCOLLECTIONDATA = '/system-configuration/custom-field-collections/metadata/reload',

  REPORT_GEN_INSTANT = '/trigger-report',
  REPORT_GEN_PREVIEW_REPORT = '/preview-report',
  FETCH_STORAGE_CHANNELS = '/system-configuration/storage-channels/available',
  FETCH_DELIVERY_CHANNELS = '/system-configuration/delivery-channels/available',

  PRETOKENIZE_AES = '/helper/aes',

  TRACELOGS_GETALL = '@search/report-audit-log',
  TRACELOGS_SEARCH = '@search/report-audit-log',
  TRACELOGS_INQ = '/audit-log/inq',
  JOBLOGS_INQ = '/inq',
  RETRY_JOB = '/jobs',

  BILLING_POLICY_CREATE = '/billing/policy/create',
  BILLING_INVOICE_CREATE_DRAFT = '/billing/invoice/create-draft',
  BILLING_INVOICE_ISSUE = '/billing/invoice',
  BILLING_INVOICE_GETALL = '/billing/invoice/getAll',

  MERCHANT_GETALL = '/merchant/getAll',

  PREVIEW_REPORT = '/preview-s3-report'
}
