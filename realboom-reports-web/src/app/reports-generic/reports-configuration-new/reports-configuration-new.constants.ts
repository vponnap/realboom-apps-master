import { reportFrequencyEnum } from '../../shared/model';
import { RptStep } from '../../shared/stepper/rpt-stepper.models';

/**
 * Constants of the report configuration screen (form, read-only dialog and product picker). Codes that go to or come
 * from the backend (CSV, XLSX, MAILGUN, HOURLY_4, ...) stay untranslated values; labels are translation keys.
 */

/** Root of every translation key of this area. */
export const RC_I18N = 'reports.reportConfig';

const T = `${RC_I18N}.toasts`;

/** Toast titles and messages (translation keys). */
export const RC_TOAST_KEYS = {
  retrieve: `${T}.retrieve`,
  retrieveSuccessful: `${T}.retrieveSuccessful`,
  success: `${T}.success`,
  apiFailed: `${T}.apiFailed`,
  error: `${T}.error`,
  dismiss: `${T}.dismiss`,
  productNamesLoaded: `${T}.productNamesLoaded`,
  productNamesFetchFailed: `${T}.productNamesFetchFailed`,
  productNamesUnable: `${T}.productNamesUnable`,
  invalidResponse: `${T}.invalidResponse`,
  reportFormatsLoaded: `${T}.reportFormatsLoaded`,
  reportFormatsFailed: `${T}.reportFormatsFailed`,
  noTemplates: `${T}.noTemplates`,
  templatesFailed: `${T}.templatesFailed`,
  collectionsFailed: `${T}.collectionsFailed`,
  fieldsFailed: `${T}.fieldsFailed`,
  fieldsLoaded: `${T}.fieldsLoaded`,
  connectionFailed: `${T}.connectionFailed`,
  saveFailed: `${T}.saveFailed`,
  failed: `${T}.failed`,
  configFetchFailed: `${T}.configFetchFailed`,
  customFieldsLoaded: `${T}.customFieldsLoaded`,
  customFieldsFailed: `${T}.customFieldsFailed`,
  noDataToGenerate: `${T}.noDataToGenerate`,
  previewGenerated: `${T}.previewGenerated`,
  reportGenerationFailed: `${T}.reportGenerationFailed`,
  unexpectedResponse: `${T}.unexpectedResponse`,
  sheetReadFailed: `${T}.sheetReadFailed`,
  noData: `${T}.noData`,
  instantGenerated: `${T}.instantGenerated`,
  previewFailed: `${T}.previewFailed`,
  instantFailed: `${T}.instantFailed`,
  deliveryChannelsLoaded: `${T}.deliveryChannelsLoaded`,
  deliveryChannelsFailed: `${T}.deliveryChannelsFailed`,
  deliveryChannelsUnable: `${T}.deliveryChannelsUnable`,
  duplicateCcEmail: `${T}.duplicateCcEmail`,
  duplicateToEmail: `${T}.duplicateToEmail`,
  previewUnavailable: `${T}.previewUnavailable`,
} as const;

/** Titles of the Luckysheet preview (sheet tab / info bar). */
export const RC_PREVIEW_KEYS = {
  excelTitle: `${RC_I18N}.preview.excelTitle`,
  csvSheetName: `${RC_I18N}.preview.csvSheetName`,
} as const;

/** Luckysheet polling while the preview container / global script becomes available. */
export const RC_LUCKYSHEET_POLL = {
  intervalMs: 100,
  maxAttempts: 100,
} as const;

/** Option cards: a code (never translated) plus the key of its description. */
export interface RcOptionCard {
  key: string;
  type?: string;
  icon: string;
  title: string;
  /** Translation key of the title when the title is a label (otherwise `title` is a code shown as is). */
  titleKey?: string;
  subtitleKey: string;
}

/** Storage channels offered by `FETCH_STORAGE_CHANNELS`; the title is the channel code. */
export const RC_STORAGE_OPTIONS: ReadonlyArray<RcOptionCard> = [
  { key: 'SFTP', type: 'SFTP', icon: 'bi-send', title: 'SFTP', subtitleKey: `${RC_I18N}.storage.SFTP` },
  { key: 'MOUNT', type: 'MOUNT', icon: 'bi-folder', title: 'MOUNT', subtitleKey: `${RC_I18N}.storage.MOUNT` },
  { key: 'CLOUD', type: 'CLOUD', icon: 'bi-cloud', title: 'CLOUD', subtitleKey: `${RC_I18N}.storage.CLOUD` },
];

/** Schedule modes (the CRON_EXPRESSION card is kept out of the list like in the original). */
export const RC_CRON_SCHEDULES: ReadonlyArray<RcOptionCard> = [
  {
    key: 'SCHEDULE_BUILDER',
    icon: 'bi bi-calendar-event',
    title: 'SCHEDULE_BUILDER',
    titleKey: `${RC_I18N}.schedule.SCHEDULE_BUILDER.title`,
    subtitleKey: `${RC_I18N}.schedule.SCHEDULE_BUILDER.subtitle`,
  },
  {
    key: 'MANUAL',
    icon: 'bi bi-hand-index',
    title: 'MANUAL',
    titleKey: `${RC_I18N}.schedule.MANUAL.title`,
    subtitleKey: `${RC_I18N}.schedule.MANUAL.subtitle`,
  },
];

/** File formats; the title is the format code. */
export const RC_REPORT_FORMATS: ReadonlyArray<RcOptionCard> = [
  { key: 'XLSX', icon: 'bi bi-file-earmark-excel', title: 'XLSX', subtitleKey: `${RC_I18N}.formats.XLSX` },
  { key: 'CSV', icon: 'bi bi-file-earmark-spreadsheet', title: 'CSV', subtitleKey: `${RC_I18N}.formats.CSV` },
  { key: 'PDF', icon: 'bi bi-file-earmark-pdf', title: 'PDF', subtitleKey: `${RC_I18N}.formats.PDF` },
];

/** Report types (shown through their label key). */
export const RC_REPORT_TYPES: ReadonlyArray<RcOptionCard> = [
  {
    key: 'GENERAL',
    icon: 'bi bi-file-earmark-text',
    title: 'GENERAL',
    titleKey: `${RC_I18N}.types.GENERAL.title`,
    subtitleKey: `${RC_I18N}.types.GENERAL.subtitle`,
  },
  {
    key: 'SUMMARY',
    icon: 'bi bi-clipboard-data',
    title: 'SUMMARY',
    titleKey: `${RC_I18N}.types.SUMMARY.title`,
    subtitleKey: `${RC_I18N}.types.SUMMARY.subtitle`,
  },
  {
    key: 'DETAILED_SUMMARY',
    icon: 'bi bi-journal-richtext',
    title: 'DETAILED_SUMMARY',
    titleKey: `${RC_I18N}.types.DETAILED_SUMMARY.title`,
    subtitleKey: `${RC_I18N}.types.DETAILED_SUMMARY.subtitle`,
  },
];

/** Frequencies offered in the schedule step (the HOURLY_* ones are intentionally not offered). */
export const RC_FREQUENCY_OPTIONS: ReadonlyArray<{ value: reportFrequencyEnum; labelKey: string }> = [
  { value: reportFrequencyEnum.DAILY, labelKey: `${RC_I18N}.frequency.DAILY` },
  { value: reportFrequencyEnum.WEEKLY, labelKey: `${RC_I18N}.frequency.WEEKLY` },
  { value: reportFrequencyEnum.MONTHLY, labelKey: `${RC_I18N}.frequency.MONTHLY` },
];

export const RC_DAY_OF_WEEK_OPTIONS: ReadonlyArray<string> = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'];

export const RC_DAY_OF_MONTH_OPTIONS: ReadonlyArray<string> = [
  '01', '02', '03', '04', '05', '06', '07', '08', '09', '10',
  '11', '12', '13', '14', '15', '16', '17', '18', '19', '20',
  '21', '22', '23', '24', '25', '26', '27', '28', '29', '30', '31',
];

export const RC_PAYMENT_NETWORKS: ReadonlyArray<string> = ['VISA', 'MC', 'RUPAY', 'UPI_NPCI'];
export const RC_TRANSACTION_TYPES: ReadonlyArray<string> = ['PURCHASE', 'REJECT', 'REFUND', 'REVERSAL', 'PREAUTH'];
export const RC_RULE_TYPES: ReadonlyArray<string> = [
  'AUTH', 'INCREMENTAL_PREAUTH', 'PREAUTHCOMPLETION', 'REFUND', 'REVERSAL_TIMED_OUT', 'REVERSAL', 'PREAUTH',
  'PREAUTHCANCELLATION',
];
export const RC_DETAILED_TXN_TYPES: ReadonlyArray<string> = [...RC_RULE_TYPES];
export const RC_SUMMARY_TXN_TYPES: ReadonlyArray<string> = ['PURCHASE', 'REJECT', 'REFUND', 'REVERSAL', 'VOID', 'PREAUTH'];
export const RC_RULE_STATUSES: ReadonlyArray<string> = ['APPROVED', 'FAILED', 'REFUNDED', 'REVERSED', 'DECLINED', 'INITIATED'];
export const RC_MERCHANT_SELECTION_TYPES: ReadonlyArray<string> = ['ALL', 'SPECIFIC'];
export const RC_CARD_NETWORKS: ReadonlyArray<string> = ['VISA', 'MASTERCARD', 'RUPAY', 'UPI'];
export const RC_NETWORKS: ReadonlyArray<string> = ['VISA', 'MC', 'RUPAY'];
export const RC_DEVICE_CHANNELS: ReadonlyArray<string> = ['PG'];
export const RC_ACQUIRING_TYPES: ReadonlyArray<string> = ['ONUS', 'OFFUS'];
export const RC_SETTLEMENT_TYPES: ReadonlyArray<string> = ['DOMESTIC', 'INTERNATIONAL'];
export const RC_ALL_TXN_TYPES: ReadonlyArray<string> = [
  'AUTH', 'INCREMENTAL_PREAUTH', 'PREAUTHCOMPLETION', 'REFUND', 'REVERSAL_TIMED_OUT', 'REVERSAL', 'PREAUTH',
  'PREAUTHCANCELLATION', 'REJECT',
];
export const RC_FIELD_TYPE_OPTIONS: ReadonlyArray<string> = [
  'STRING', 'INTEGER', 'DECIMAL', 'BOOLEAN', 'DATE', 'DATERANGE', 'TIME', 'DATETIME',
];

/** Filter operator option: the value goes to the backend, the label is a translation key. */
export interface RcOperatorOption {
  value: string;
  labelKey: string;
}

const op = (value: string, name: string): RcOperatorOption => ({ value, labelKey: `${RC_I18N}.operators.${name}` });

/** Operators offered per filter field type. */
export const RC_OPERATORS_BY_FIELD_TYPE: Readonly<Record<string, ReadonlyArray<RcOperatorOption>>> = {
  STRING: [
    op('EQ', 'equals'), op('NE', 'notEquals'), op('LIKE', 'contains'), op('STARTS_WITH', 'startsWith'),
    op('ENDS_WITH', 'endsWith'), op('IN', 'in'), op('NOT_IN', 'notIn'), op('IS_NULL', 'isNull'),
    op('IS_NOT_NULL', 'isNotNull'),
  ],
  INTEGER: [
    op('EQ', 'equals'), op('NE', 'notEquals'), op('GT', 'greaterThan'), op('GTE', 'greaterThanOrEqual'),
    op('LT', 'lessThan'), op('LTE', 'lessThanOrEqual'), op('BETWEEN', 'between'),
  ],
  DECIMAL: [
    op('EQ', 'equals'), op('NE', 'notEquals'), op('GT', 'greaterThan'), op('GTE', 'greaterThanOrEqual'),
    op('LT', 'lessThan'), op('LTE', 'lessThanOrEqual'), op('BETWEEN', 'between'),
  ],
  BOOLEAN: [op('EQ', 'equals'), op('IS_NULL', 'isNull'), op('IS_NOT_NULL', 'isNotNull')],
  DATE: [op('EQ', 'equals'), op('GT', 'after'), op('LT', 'before'), op('BETWEEN', 'between')],
  DATERANGE: [op('BETWEEN', 'between')],
  TIME: [op('EQ', 'equals'), op('GT', 'after'), op('LT', 'before')],
  DATETIME: [op('EQ', 'equals'), op('GT', 'after'), op('LT', 'before'), op('BETWEEN', 'between')],
};

/** Page the report templates are searched with. */
export const RC_TEMPLATE_SEARCH = {
  page: 0,
  size: 20,
  requestSize: 30,
  sortField: 'id',
  sortOrder: 'DESC',
} as const;

/** Highest step index (0 = format ... 4 = review and save). */
export const RC_LAST_STEP = 4;

/** Mandatory-execution-mode codes used when clearing inactive selections on save. */
export const RC_EXECUTION_MODES = { scheduler: 'SCHEDULER', custom: 'CUSTOM' } as const;

/** Delivery channel every configuration is saved with. */
export const RC_DELIVERY_CHANNEL = 'NMS';

/** Report format codes the preview / download understands. */
export const RC_FILE_EXTENSIONS: Readonly<Record<string, string>> = { PDF: 'pdf', XLSX: 'xlsx' };
export const RC_DEFAULT_FILE_EXTENSION = 'csv';

/** Validation patterns of the form (kept identical to the original template attributes). */
export const RC_EMAIL_PATTERN = '^([A-Za-z0-9*](\\.|_){0,1})+[A-Z|a-z|0-9][@][a-z|A-Z]+[\\.]{1}[a-z|A-Z]([a-z|A-Z]){1,2}$';
export const RC_FILE_NAME_PATTERN = '^[A-Za-z0-9_\\- ]+$';

/** Example shown in the cron help (a code sample, not translated). */
export const RC_CRON_EXAMPLE = '0 0 19 * * *';

/** Fixed column set offered before the real field list is known (kept from the original `fetchColumns`). */
export const RC_DEFAULT_AVAILABLE_COLUMNS: ReadonlyArray<string> = ['_id', 'txnId', 'amount', 'currency', 'status', 'createdAt'];

/* ---------------------------------------------------------------------------------------------------------------
 * Wizard (vertical stepper) of the create / edit screen.
 * ------------------------------------------------------------------------------------------------------------- */

const STEP_NAV = `${RC_I18N}.stepNav`;

/** A wizard step: what the stepper shows plus the one-line description under the card title. */
export interface RcWizardStep extends RptStep {
  description: string;
}

/** The wizard steps, in order (index = `step`). Titles, summaries and descriptions are translation keys. */
export const RC_WIZARD_STEPS: readonly RcWizardStep[] = [
  { key: 'format', title: `${STEP_NAV}.format.title`, summary: `${STEP_NAV}.format.summary`, description: `${STEP_NAV}.format.description`, icon: 'bi-file-earmark-text' },
  { key: 'collections', title: `${STEP_NAV}.collections.title`, summary: `${STEP_NAV}.collections.summary`, description: `${STEP_NAV}.collections.description`, icon: 'bi-database' },
  { key: 'schedule', title: `${STEP_NAV}.schedule.title`, summary: `${STEP_NAV}.schedule.summary`, description: `${STEP_NAV}.schedule.description`, icon: 'bi-calendar-event' },
  { key: 'generation', title: `${STEP_NAV}.generation.title`, summary: `${STEP_NAV}.generation.summary`, description: `${STEP_NAV}.generation.description`, icon: 'bi-send' },
  { key: 'review', title: `${STEP_NAV}.review.title`, summary: `${STEP_NAV}.review.summary`, description: `${STEP_NAV}.review.description`, icon: 'bi-clipboard-check' },
];

/** Index of the review step. */
export const RC_REVIEW_STEP = 4;

/** Translation keys of the page header and the stepper status line. */
export const RC_WIZARD_TEXT_KEYS = {
  pageSubtitle: `${RC_I18N}.page.subtitle`,
  applicationBadge: `${RC_I18N}.page.applicationBadge`,
  savedAt: `${STEP_NAV}.savedAt`,
  autosaveHint: `${STEP_NAV}.autosaveHint`,
  saveConfiguration: `${RC_I18N}.buttons.saveConfiguration`,
} as const;

/** Why "Next" (or "Save") is not available yet; `fillIn` / `fix` take the translated field names as `{{fields}}`. */
export const RC_NEXT_BLOCKED_KEYS = {
  fillIn: `${RC_I18N}.nextBlocked.fillIn`,
  fix: `${RC_I18N}.nextBlocked.fix`,
  generic: `${RC_I18N}.nextBlocked.generic`,
  listSeparator: `${RC_I18N}.nextBlocked.listSeparator`,
  selectFormat: `${RC_I18N}.nextBlocked.selectFormat`,
  noFormats: `${RC_I18N}.nextBlocked.noFormats`,
  selectSchedule: `${RC_I18N}.nextBlocked.selectSchedule`,
  addRecipient: `${RC_I18N}.nextBlocked.addRecipient`,
  selectStorage: `${RC_I18N}.nextBlocked.selectStorage`,
} as const;

/** Joins several reasons of the "why is Next disabled" line. */
export const RC_NEXT_BLOCKED_SEPARATOR = ' · ';

/**
 * Form control name up to its first `_` (`outputFileName_0` -> `outputFileName`) -> translation key of its label, used to name the
 * fields that block "Next". Controls not listed are reported with the generic text.
 */
export const RC_CONTROL_LABEL_KEYS: Readonly<Record<string, string>> = {
  outputFileName: `${RC_I18N}.labels.fileName`,
  merchantSelectTyp: `${RC_I18N}.labels.merchantSelectionType`,
  merchantIds: `${RC_I18N}.labels.merchantNames`,
  sourceCollection: `${RC_I18N}.labels.collectionNames`,
  collectionInput: `${RC_I18N}.labels.collectionNames`,
  reportColumn: `${RC_I18N}.labels.headerColumns`,
  encColumn: `${RC_I18N}.labels.sensitiveColumns`,
  sensitiveColumn: `${RC_I18N}.labels.sensitiveColumns`,
  amtFeld: `${RC_I18N}.labels.amountField`,
  amtField: `${RC_I18N}.labels.amountField`,
  dtFeld: `${RC_I18N}.labels.dateField`,
  dateField: `${RC_I18N}.labels.dateField`,
  pmtFld: `${RC_I18N}.labels.paymentNetworks`,
  netw: `${RC_I18N}.labels.networks`,
  txnTyp: `${RC_I18N}.labels.transactionTypes`,
  devc: `${RC_I18N}.labels.deviceChannels`,
  acqTyp: `${RC_I18N}.labels.acquiringTypes`,
  settyp: `${RC_I18N}.labels.settlementTypes`,
  bsCollection: `${RC_I18N}.labels.baseCollectionName`,
  frCollection: `${RC_I18N}.labels.fromCollectionName`,
  unqFld: `${RC_I18N}.labels.baseCollectionUniqueField`,
  frgnFld: `${RC_I18N}.labels.fromCollectionForeignField`,
  freq: `${RC_I18N}.labels.frequency`,
  dyWek: `${RC_I18N}.labels.dayOfWeek`,
  dyMnth: `${RC_I18N}.labels.dayOfMonth`,
  tme: `${RC_I18N}.labels.time`,
  cronExpression: `${RC_I18N}.labels.cronExpression`,
  cond: `${RC_I18N}.labels.condition`,
  rsnkey: `${RC_I18N}.labels.fieldName`,
  opr: `${RC_I18N}.labels.operator`,
  string: `${RC_I18N}.labels.fieldValue`,
  numb: `${RC_I18N}.labels.fieldValue`,
  decm: `${RC_I18N}.labels.fieldValue`,
  date: `${RC_I18N}.labels.fieldValue`,
  uDateTime: `${RC_I18N}.labels.fieldValue`,
  sDate: `${RC_I18N}.labels.fieldValue`,
  eDate: `${RC_I18N}.labels.fieldValue`,
  subject: `${RC_I18N}.labels.emailSubject`,
  tomail: `${RC_I18N}.labels.toEmails`,
  ccmail: `${RC_I18N}.labels.ccEmails`,
};

/** State of the report formats of the selected application (they come from its System configuration). */
export type RcFormatsStatus = 'idle' | 'loading' | 'ready' | 'empty' | 'error';

/** Texts of the "no report formats configured" empty state and its error / loading variants. */
export const RC_FORMATS_STATE_KEYS = {
  loading: `${RC_I18N}.formatsState.loading`,
  emptyTitle: `${RC_I18N}.formatsState.emptyTitle`,
  emptyBody: `${RC_I18N}.formatsState.emptyBody`,
  emptyAction: `${RC_I18N}.formatsState.emptyAction`,
  emptyNoAccess: `${RC_I18N}.formatsState.emptyNoAccess`,
  errorBody: `${RC_I18N}.formatsState.errorBody`,
  retry: `${RC_I18N}.formatsState.retry`,
} as const;

/** Where the report formats of an application are set up (the System configuration list of the reports portal). */
export const RC_SYSTEM_CONFIG_ROUTE = '/reports/csearch/SYSTEM_CONFIGURATION';

/**
 * Report scope as ONE choice. In the model it stays two booleans (`productSpecific`, `merchantSpecific`); the
 * component keeps them mutually exclusive (productSelect / merchantSelect), and "neither" stays allowed.
 */
export type RcReportScope = 'APPLICATION' | 'MERCHANT';

export interface RcScopeOption {
  value: RcReportScope;
  icon: string;
  titleKey: string;
  descriptionKey: string;
}

export const RC_SCOPE_OPTIONS: ReadonlyArray<RcScopeOption> = [
  { value: 'APPLICATION', icon: 'bi-app-indicator', titleKey: `${RC_I18N}.labels.productSpecific`, descriptionKey: `${RC_I18N}.scope.APPLICATION` },
  { value: 'MERCHANT', icon: 'bi-shop', titleKey: `${RC_I18N}.labels.merchantSpecific`, descriptionKey: `${RC_I18N}.scope.MERCHANT` },
];

export const RC_SCOPE_KEYS = {
  legend: `${RC_I18N}.scope.legend`,
  hint: `${RC_I18N}.scope.hint`,
  clear: `${RC_I18N}.scope.clear`,
  none: `${RC_I18N}.scope.none`,
} as const;

/** Label keys of the merchant selection codes (the code goes to the backend untranslated). */
export const RC_MERCHANT_SELECTION_LABEL_KEYS: Readonly<Record<string, string>> = {
  ALL: `${RC_I18N}.merchantSelection.ALL`,
  SPECIFIC: `${RC_I18N}.merchantSelection.SPECIFIC`,
};

/** Label keys of the report type codes shown in the review. */
export const RC_REPORT_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  GENERAL: `${RC_I18N}.types.GENERAL.title`,
  SUMMARY: `${RC_I18N}.types.SUMMARY.title`,
  DETAILED_SUMMARY: `${RC_I18N}.types.DETAILED_SUMMARY.title`,
};

/** Label keys of the schedule option codes shown in the review. */
export const RC_SCHEDULE_LABEL_KEYS: Readonly<Record<string, string>> = {
  SCHEDULE_BUILDER: `${RC_I18N}.schedule.SCHEDULE_BUILDER.title`,
  MANUAL: `${RC_I18N}.schedule.MANUAL.title`,
};

/** The schedule in words (from the builder's frequency, day and time; no cron parsing). */
export const RC_SCHEDULE_SUMMARY_KEYS: Readonly<Record<string, string>> = {
  DAILY: `${RC_I18N}.scheduleSummary.DAILY`,
  WEEKLY: `${RC_I18N}.scheduleSummary.WEEKLY`,
  MONTHLY: `${RC_I18N}.scheduleSummary.MONTHLY`,
  MANUAL: `${RC_I18N}.scheduleSummary.MANUAL`,
};

/** Translation keys of the review summary. */
export const RC_REVIEW_KEYS = {
  edit: `${RC_I18N}.review.edit`,
  editSection: `${RC_I18N}.review.editSection`,
  reportType: `${RC_I18N}.review.reportType`,
  scope: `${RC_I18N}.review.scope`,
  multiSource: `${RC_I18N}.review.multiSource`,
  yes: `${RC_I18N}.review.yes`,
  no: `${RC_I18N}.review.no`,
  scheduleOption: `${RC_I18N}.review.scheduleOption`,
  schedule: `${RC_I18N}.review.schedule`,
  merchants: `${RC_I18N}.review.merchants`,
  readyTitle: `${RC_I18N}.review.readyTitle`,
  readyInfo: `${RC_I18N}.review.readyInfo`,
  removeReport: `${RC_I18N}.review.removeReport`,
} as const;

/** Shown for a value that is not set in the review summary. */
export const RC_EMPTY_VALUE = '—';

/** Time format of the "Draft saved at" line (rouDate pipe). */
export const RC_SAVED_AT_TIME_FORMAT = 'shortTime';
