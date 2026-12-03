import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';

/** Filter field (search panel model) -> field name sent in the search request. Only these filters are sent. */
export const SEARCH_FIELD_MAPPINGS: Readonly<Record<string, string>> = {
  productName: 'productName',
  databaseProvider: 'databaseProvider',
  mailProvider: 'mailProvider',
  storageProvider: 'storageProvider',
  reportFormat: 'reportFormat',
  fileName: 'fileName',
  filePath: 'filePath',
  fileStatus: 'fileStatus',
  fileGeneratedDate: 'fileGeneratedDate',
  fileGeneratedTime: 'fileGeneratedTime',
  deliveryChannel: 'deliveryChannel',
  deliveryStatus: 'deliveryStatus',
  merchantId: 'merchantId',
};

/** Filter fields whose value is a date and is sent as yyyy-MM-dd. */
export const SEARCH_DATE_FIELDS: readonly string[] = [
  'ruleCreatedDate',
  'txnDate',
  'saleDate',
  'statusDate',
  'transmissionDateTime',
  'authDate',
  'fileGeneratedDate',
  'siStartDate',
  'siEndDate',
  'txnFromDate',
  'txnToDate',
  'authFromDate',
  'authToDate',
];

/** Range filters: the "from" fields are sent with GTE, the "to" fields with LTE, everything else with EQUAL. */
export const SEARCH_OPERATOR_GTE_FIELDS: readonly string[] = ['txnFromDate', 'authFromDate'];
export const SEARCH_OPERATOR_LTE_FIELDS: readonly string[] = ['txnToDate', 'authToDate'];

/** Lists that search inside a nested document path. */
export const NESTED_PATH_BY_TABLE: Readonly<Record<string, string>> = {
  GET_ROUTING_RULES: 'swttxnrecordlogs',
};

export const TABLE_PAGE_SIZE_OPTIONS: readonly number[] = [5, 10, 25, 50];
export const TABLE_DEFAULT_PAGE_SIZE = 10;

/** Date formats of the timestamp columns (shown through rouDate in the user's timezone). */
export const TABLE_TIMESTAMP_FORMAT = 'dd/MM/yyyy hh:mm a';
export const TABLE_AUDIT_DATE_FORMAT = 'dd-MM-yyyy hh:mm:ss a';

/** Value of `ReportsMetadata.fileStorageChannel` whose download goes through a presigned URL. */
export const CLOUD_STORAGE_CHANNEL = 'CLOUD';
/** `fileStatus` of a report that can be downloaded and previewed; any other status offers a retry. */
export const FILE_STATUS_GENERATED = 'GENERATED';
/** `status` of an accepted retry job. */
export const JOB_STATUS_QUEUED = 'QUEUED';

/** Date columns and their display formats (shown through RouTimezoneService in the user's timezone). */
export const DATE_COLUMN_FORMATS: Readonly<Record<string, string>> = {
  timestamp: TABLE_TIMESTAMP_FORMAT,
  createdAt: TABLE_AUDIT_DATE_FORMAT,
  updatedAt: TABLE_AUDIT_DATE_FORMAT,
};

/** Translation keys of a list screen's page header (title and subtitle under `reports.common.page.*`). */
export interface TablePageHeaderKeys {
  readonly title: string;
  readonly subtitle: string;
}

/** Kicker (section name) shown above every list's title. */
export const TABLE_PAGE_KICKER_KEY = 'reports.common.page.kicker';

/** Page header of each list, by list name (`tableID`). */
export const TABLE_PAGE_HEADER_KEYS: Readonly<Record<string, TablePageHeaderKeys>> = {
  REPORTS: { title: 'reports.common.page.reports.title', subtitle: 'reports.common.page.reports.subtitle' },
  REPORTS_CONFIGURATION: { title: 'reports.common.page.reportConfig.title', subtitle: 'reports.common.page.reportConfig.subtitle' },
  REPORTS_TEMPLATE: { title: 'reports.common.page.templates.title', subtitle: 'reports.common.page.templates.subtitle' },
  REPORTS_CUSTOM_FIELDS: { title: 'reports.common.page.customFields.title', subtitle: 'reports.common.page.customFields.subtitle' },
  SYSTEM_CONFIGURATION: { title: 'reports.common.page.systemConfig.title', subtitle: 'reports.common.page.systemConfig.subtitle' },
  AUDITLOG: { title: 'reports.common.page.auditLog.title', subtitle: 'reports.common.page.auditLog.subtitle' },
};

/** Header of a list that is not in TABLE_PAGE_HEADER_KEYS. */
export const TABLE_PAGE_HEADER_FALLBACK: TablePageHeaderKeys = {
  title: 'reports.common.page.fallback.title',
  subtitle: 'reports.common.page.fallback.subtitle',
};

/** The template list: column holding the template kind (STYLE | HTML). */
export const TEMPLATE_KIND_COLUMN = 'templateKind';

/** Template list rows: actions whose privilege (and endpoint) depend on the template kind. */
export type TemplateRowAction = 'edit' | 'delete';

/**
 * Privilege codes behind Edit and Delete of a template row, by kind (any one code is enough). A row whose kind is not
 * known (the search index may not carry it) offers the action to holders of either code; Delete then asks /inq for the
 * kind before calling the matching endpoint.
 */
export const TEMPLATE_ROW_ACTION_PRIVILEGES: Readonly<Record<'STYLE' | 'HTML' | 'UNKNOWN', Readonly<Record<TemplateRowAction, readonly string[]>>>> = {
  STYLE: {
    edit: [REPORTS_PRIVILEGES.templateSave],
    delete: [REPORTS_PRIVILEGES.templateRemove],
  },
  HTML: {
    edit: [REPORTS_PRIVILEGES.htmlTemplateSave],
    delete: [REPORTS_PRIVILEGES.htmlTemplateRemove],
  },
  UNKNOWN: {
    edit: [REPORTS_PRIVILEGES.templateSave, REPORTS_PRIVILEGES.htmlTemplateSave],
    delete: [REPORTS_PRIVILEGES.templateRemove, REPORTS_PRIVILEGES.htmlTemplateRemove],
  },
};

/** Shown in the Type column when a row does not carry its kind. */
export const TEMPLATE_KIND_UNKNOWN_TEXT = '-';
