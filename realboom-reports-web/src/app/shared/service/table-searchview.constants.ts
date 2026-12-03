import { REPORTS_PRIVILEGES, ReportsPrivilegeCode } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../api-enum';

/** The six lists the generic table screen shows (route `data.tableId`). The ids are the original ones. */
export const TABLE_IDS = {
  systemConfiguration: 'SYSTEM_CONFIGURATION',
  customFields: 'REPORTS_CUSTOM_FIELDS',
  template: 'REPORTS_TEMPLATE',
  configuration: 'REPORTS_CONFIGURATION',
  reports: 'REPORTS',
  auditLog: 'AUDITLOG',
} as const;

export type ReportsTableId = (typeof TABLE_IDS)[keyof typeof TABLE_IDS];

/** Translation key of a column label, by table and field name. Field names are the API's; only the label is translated. */
export type ColumnLabelKeys = Readonly<Record<string, string>>;

const COLUMNS_NS = 'reports.common.columns.';

/** Column label keys per list. Insertion order is the column order (same as the original). */
export const TABLE_COLUMN_LABEL_KEYS: Readonly<Record<ReportsTableId, ColumnLabelKeys>> = {
  SYSTEM_CONFIGURATION: {
    productName: COLUMNS_NS + 'productName',
    description: COLUMNS_NS + 'description',
    databaseProvider: COLUMNS_NS + 'database',
    storageProvider: COLUMNS_NS + 'fileStorage',
    version: COLUMNS_NS + 'version',
    active: COLUMNS_NS + 'active',
    action: COLUMNS_NS + 'actions',
  },
  REPORTS_CUSTOM_FIELDS: {
    productName: COLUMNS_NS + 'productName',
    customFieldConfigSourceCollections: COLUMNS_NS + 'sourceCollections',
    version: COLUMNS_NS + 'version',
    active: COLUMNS_NS + 'active',
    action: COLUMNS_NS + 'actions',
  },
  REPORTS_CONFIGURATION: {
    productName: COLUMNS_NS + 'productName',
    outputFileName: COLUMNS_NS + 'fileName',
    reportFormat: COLUMNS_NS + 'reportFormat',
    reportFrequency: COLUMNS_NS + 'frequency',
    scheduleTime: COLUMNS_NS + 'scheduledTime',
    active: COLUMNS_NS + 'active',
    action: COLUMNS_NS + 'actions',
  },
  REPORTS: {
    productName: COLUMNS_NS + 'product',
    reportFormat: COLUMNS_NS + 'type',
    fileName: COLUMNS_NS + 'fileName',
    fileStatus: COLUMNS_NS + 'status',
    fileStorageChannel: COLUMNS_NS + 'storage',
    totalRecordsProcessed: COLUMNS_NS + 'totalRecords',
    fileGeneratedDate: COLUMNS_NS + 'genDate',
    fileGeneratedTime: COLUMNS_NS + 'genTime',
    merchantId: COLUMNS_NS + 'merchantId',
    action: COLUMNS_NS + 'actions',
  },
  AUDITLOG: {
    timestamp: COLUMNS_NS + 'dateTime',
    resource: COLUMNS_NS + 'url',
    userId: COLUMNS_NS + 'requestedBy',
    statusCode: COLUMNS_NS + 'status',
    isSuccess: COLUMNS_NS + 'success',
    action: COLUMNS_NS + 'actions',
  },
  REPORTS_TEMPLATE: {
    productName: COLUMNS_NS + 'productName',
    templateName: COLUMNS_NS + 'templateName',
    templateKind: COLUMNS_NS + 'templateKind',
    description: COLUMNS_NS + 'description',
    reportFormat: COLUMNS_NS + 'reportFormat',
    version: COLUMNS_NS + 'version',
    active: COLUMNS_NS + 'active',
    action: COLUMNS_NS + 'actions',
  },
};

/** API paths of one list. `download` and `delete` exist only for some lists (the original returned undefined). */
export interface TableApiPaths {
  readonly getAll: APIPath;
  readonly search: APIPath;
  readonly delete?: APIPath;
  readonly download?: APIPath;
}

export const TABLE_API_PATHS: Readonly<Record<ReportsTableId, TableApiPaths>> = {
  SYSTEM_CONFIGURATION: {
    getAll: APIPath.SYSTEM_CONFIGURATION_GETALL,
    search: APIPath.SYSTEM_CONFIGURATION_SEARCH,
    delete: APIPath.SYSTEM_CONFIGURATION_DELETE,
  },
  REPORTS_CUSTOM_FIELDS: {
    getAll: APIPath.REPORTS_CUSTOMFIELDS_GETALL,
    search: APIPath.REPORTS_CUSTOMFIELDS_SEARCH,
    delete: APIPath.REPORT_CUSTOMFIELDS_DELETE,
  },
  REPORTS_CONFIGURATION: {
    getAll: APIPath.REPORTS_CONFIGURATION_GETALL,
    search: APIPath.REPORTS_CONFIGURATION_SEARCH,
    delete: APIPath.REPORTS_CONFIGURATION_DELETE,
  },
  REPORTS: {
    getAll: APIPath.REPORTS_GETALL,
    search: APIPath.REPORTS_SEARCH,
    download: APIPath.REPORTS_DOWNLOAD,
  },
  AUDITLOG: {
    getAll: APIPath.TRACELOGS_GETALL,
    search: APIPath.TRACELOGS_SEARCH,
  },
  REPORTS_TEMPLATE: {
    getAll: APIPath.REPORTS_TEMPLATE_CONFIGURATION_GETALL,
    search: APIPath.REPORTS_TEMPLATE_CONFIGURATION_SEARCH,
    delete: APIPath.REPORTS_TEMPLATE_CONFIGURATION_DELETE,
  },
};

/**
 * Privilege code behind each row/toolbar action of one list. An action with no code is not offered for that list.
 * They replace the original bit-string checks (`isNewAllowed`, `isInqAllowed`, `isDeleteAllowed`, ...).
 */
export interface TableActionPrivileges {
  readonly create?: ReportsPrivilegeCode;
  readonly view?: ReportsPrivilegeCode;
  readonly edit?: ReportsPrivilegeCode;
  readonly delete?: ReportsPrivilegeCode;
  readonly preview?: ReportsPrivilegeCode;
  readonly download?: ReportsPrivilegeCode;
  readonly retry?: ReportsPrivilegeCode;
  /** Filter panel and clear: the list's own query privilege. */
  readonly search: ReportsPrivilegeCode;
}

const P = REPORTS_PRIVILEGES;

export const TABLE_ACTION_PRIVILEGES: Readonly<Record<ReportsTableId, TableActionPrivileges>> = {
  SYSTEM_CONFIGURATION: {
    create: P.systemConfigCreate,
    view: P.systemConfigQuery,
    edit: P.systemConfigSave,
    delete: P.systemConfigRemove,
    search: P.systemConfigQuery,
  },
  REPORTS_CUSTOM_FIELDS: {
    view: P.customFieldQuery,
    edit: P.customFieldSave,
    search: P.customFieldQuery,
  },
  // Edit and delete of a template row depend on its kind (style or HTML): see TEMPLATE_ROW_ACTION_PRIVILEGES.
  REPORTS_TEMPLATE: {
    view: P.templateQuery,
    edit: P.templateSave,
    delete: P.templateRemove,
    search: P.templateQuery,
  },
  REPORTS_CONFIGURATION: {
    create: P.configCreate,
    view: P.configQuery,
    edit: P.configSave,
    delete: P.configRemove,
    search: P.configQuery,
  },
  REPORTS: {
    preview: P.generatedPreviewCreate,
    download: P.generatedDownloadCreate,
    retry: P.generatedRetryCreate,
    search: P.generatedQuery,
  },
  AUDITLOG: {
    view: P.auditLogQuery,
    search: P.auditLogQuery,
  },
};
