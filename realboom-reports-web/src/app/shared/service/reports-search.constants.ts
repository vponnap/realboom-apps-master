/**
 * The list screens read the platform's search service (SearchAPI, `POST /api/v1/search/elastic/{model}/getall`) instead of the
 * Elasticsearch endpoints the report service used to have. The search service stores each record in generic slots
 * (text1.., number1.., datetime1..); the tables below say which slot holds which field of the screens. The slot layout is the
 * one written down in SearchAPI's `SearchModel` and produced by Rider_ReportService's `ReportsSearchSlots`.
 */

/** An APIPath value starting with this prefix is a search-service list: `@search/<model>`. */
export const SEARCH_PATH_PREFIX = '@search/';

/** Path of the search service next to the reports one: `<gateway>/api/v1/search`. */
export const SEARCH_LIST_SUFFIX = '/elastic';
export const SEARCH_LIST_ACTION = '/getall';

export const SEARCH_REQUEST_TYPE_LIST = 'LIST';

/** Models of the search service the report screens list (the part after `@search/`). */
export const SEARCH_MODELS = {
  report: 'report',
  configuration: 'report-configuration',
  systemConfig: 'report-system-config',
  customField: 'report-custom-field',
  template: 'report-template',
  auditLog: 'report-audit-log',
  merchant: 'report-merchant',
} as const;

export type SearchModelName = (typeof SEARCH_MODELS)[keyof typeof SEARCH_MODELS];

/** How the value of a slot is shown: text as is, `boolean` from 'true'/'false', `number` as a number, `instant` as an ISO time. */
export type SlotKind = 'text' | 'boolean' | 'number' | 'instant';

export interface SlotField {
  readonly slot: string;
  readonly kind: SlotKind;
}

const text = (slot: string): SlotField => ({ slot, kind: 'text' });
const flag = (slot: string): SlotField => ({ slot, kind: 'boolean' });
const num = (slot: string): SlotField => ({ slot, kind: 'number' });
const instant = (slot: string): SlotField => ({ slot, kind: 'instant' });

/** Field of a screen -> slot of the model that holds it. */
export const SEARCH_FIELD_SLOTS: Readonly<Record<SearchModelName, Readonly<Record<string, SlotField>>>> = {
  [SEARCH_MODELS.report]: {
    productName: text('text1'),
    reportName: text('text2'),
    fileName: text('text3'),
    reportFormat: text('text4'),
    fileStatus: text('text5'),
    processingStatus: text('text6'),
    deliveryStatus: text('text7'),
    reportFrequency: text('text8'),
    merchantId: text('text9'),
    triggeredBy: text('text10'),
    triggeredByUser: text('text11'),
    filePath: text('text12'),
    executionType: text('text13'),
    deliveryChannel: text('text14'),
    fileStorageChannel: text('text15'),
    totalRecordsProcessed: num('number1'),
    fileSizeBytes: num('number2'),
    totalExecutionDurationMs: num('number3'),
    attemptCount: num('number4'),
    executionStartTime: instant('datetime1'),
    executionEndTime: instant('datetime2'),
    queuedAt: instant('datetime3'),
  },
  [SEARCH_MODELS.configuration]: {
    productName: text('text1'),
    createdBy: text('text2'),
    updatedBy: text('text3'),
    active: flag('text4'),
    deprecated: flag('text5'),
    isDeleted: flag('text6'),
    outputFileName: text('text7'),
    reportFormat: text('text8'),
    reportFrequency: text('text9'),
    scheduleTime: text('text10'),
    version: num('number1'),
    specificationCount: num('number2'),
    createdAt: instant('datetime1'),
    updatedAt: instant('datetime2'),
  },
  [SEARCH_MODELS.systemConfig]: {
    productName: text('text1'),
    databaseProvider: text('text2'),
    description: text('text3'),
    active: flag('text4'),
    createdBy: text('text5'),
    updatedBy: text('text6'),
    reportScope: text('text7'),
    storageProvider: text('text8'),
    version: num('number1'),
    createdAt: instant('datetime1'),
    updatedAt: instant('datetime2'),
  },
  [SEARCH_MODELS.customField]: {
    productName: text('text1'),
    createdBy: text('text2'),
    updatedBy: text('text3'),
    active: flag('text4'),
    deprecated: flag('text5'),
    validated: flag('text6'),
    changeReason: text('text7'),
    customFieldConfigSourceCollections: text('text8'),
    version: num('number1'),
    fieldCount: num('number2'),
    createdAt: instant('datetime1'),
    updatedAt: instant('datetime2'),
  },
  [SEARCH_MODELS.template]: {
    templateName: text('text1'),
    description: text('text2'),
    reportFormat: text('text3'),
    productName: text('text4'),
    paperSize: text('text5'),
    orientation: text('text6'),
    fontFamily: text('text7'),
    active: flag('text8'),
    templateCode: text('text9'),
    // STYLE | HTML. Read only once Rider_ReportService's ReportsSearchSlots writes it (missing: the list asks /inq).
    templateKind: text('text10'),
    version: num('number1'),
  },
  [SEARCH_MODELS.auditLog]: {
    userId: text('text1'),
    action: text('text2'),
    resource: text('text3'),
    ip: text('text4'),
    collectionId: text('text5'),
    objectClass: text('text6'),
    isSuccess: flag('text7'),
    timestamp: instant('datetime1'),
    loggedDateTime: instant('datetime2'),
  },
  [SEARCH_MODELS.merchant]: {
    productName: text('text1'),
    merchantId: text('text2'),
    mid: text('text3'),
    merchantName: text('text4'),
    subMerchantId: text('text5'),
    merchantVpa: text('text6'),
    mccCode: text('text7'),
    merchantStatus: text('text8'),
    status: text('text9'),
    organizationId: text('text10'),
    active: flag('text11'),
  },
};

/**
 * A filter on one of these fields is a filter on a time slot: the screens send a day (`yyyy-MM-dd`), the search service compares
 * instants. Value: the field the filter is applied to.
 */
export const SEARCH_DAY_FILTER_FIELDS: Readonly<Record<string, string>> = {
  fileGeneratedDate: 'executionStartTime',
};

/** Fields a row gets from another field of its own: the date and the time of the start of the generation. */
export const SEARCH_GENERATED_DATE_FIELD = 'fileGeneratedDate';
export const SEARCH_GENERATED_TIME_FIELD = 'fileGeneratedTime';
export const SEARCH_GENERATED_SOURCE_FIELD = 'executionStartTime';

/** Operator of the screens' filters -> operator of the search service. */
export const SEARCH_OPERATORS: Readonly<Record<string, string>> = {
  EQUAL: 'EQ',
  NOT_EQUAL: 'NE',
  GTE: 'GE',
  GT: 'GT',
  LTE: 'LE',
  LT: 'LT',
  LIKE: 'LIKE',
  IN: 'IN',
};

/** Sort field the screens send when they mean "newest first": the search service's own default order. */
export const SEARCH_DEFAULT_SORT_FIELD = 'id';

/** Group connector of the search service's filter tree: 0 = AND. */
export const SEARCH_CRITERIA_AND = 0;

export const SEARCH_DATE_ONLY_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

/** Ceiling of the search service's page size. */
export const SEARCH_MAX_PAGE_SIZE = 50;

/** Fallback message when the search service refuses a list without saying why. */
export const SEARCH_FAILED_MESSAGE = 'The list could not be loaded.';
