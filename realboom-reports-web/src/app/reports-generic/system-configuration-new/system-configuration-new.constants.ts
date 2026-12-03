import { StorageProvider } from '../../shared/model';
import { RptStep } from '../../shared/stepper/rpt-stepper.models';
import type { StepCompletion } from './system-configuration-new.helpers';

/** Prefix of every translation key of the system configuration screens. */
export const SYSTEM_CONFIG_I18N = 'reports.systemConfig';

/** A wizard step: what the stepper shows plus the one-line description shown under the card title. */
export interface SystemConfigStep extends RptStep {
  description: string;
}

const STEP_NAV = `${SYSTEM_CONFIG_I18N}.stepNav`;

/** The wizard steps, in order (index = `step`). Titles, summaries and descriptions are translation keys. */
export const SYSTEM_CONFIG_STEPS: readonly SystemConfigStep[] = [
  { key: 'application', title: `${STEP_NAV}.application.title`, summary: `${STEP_NAV}.application.summary`, description: `${STEP_NAV}.application.description`, icon: 'bi-gear' },
  { key: 'dataSource', title: `${STEP_NAV}.dataSource.title`, summary: `${STEP_NAV}.dataSource.summary`, description: `${STEP_NAV}.dataSource.description`, icon: 'bi-database' },
  { key: 'storage', title: `${STEP_NAV}.storage.title`, summary: `${STEP_NAV}.storage.summary`, description: `${STEP_NAV}.storage.description`, icon: 'bi-hdd' },
  { key: 'reportFormat', title: `${STEP_NAV}.reportFormat.title`, summary: `${STEP_NAV}.reportFormat.summary`, description: `${STEP_NAV}.reportFormat.description`, icon: 'bi-file-earmark-text' },
  { key: 'review', title: `${STEP_NAV}.review.title`, summary: `${STEP_NAV}.review.summary`, description: `${STEP_NAV}.review.description`, icon: 'bi-clipboard-check' },
];

/**
 * The completion flag that says step N was finished (index = step). `markStepCompletedOn` sets these when "Next" is
 * pressed on a step; the shifted names (finishing step 1 sets `storage`, step 2 sets `email`) are historical.
 */
export const STEP_DONE_FLAGS: readonly (keyof StepCompletion)[] = ['systemConfig', 'storage', 'email', 'reportFormatAndType', 'review'];

/**
 * Form control name -> translation key of the field label, used to name the fields that block "Next".
 * Controls not listed here are reported with the generic "complete the required fields" text.
 */
export const SYSTEM_CONFIG_CONTROL_LABEL_KEYS: Record<string, string> = {
  modName: `${SYSTEM_CONFIG_I18N}.fields.productName`,
  asKey: `${SYSTEM_CONFIG_I18N}.fields.aesKey`,
  des: `${SYSTEM_CONFIG_I18N}.fields.description`,
  dbProv: `${SYSTEM_CONFIG_I18N}.fields.databaseProvider`,
  keyStrPwd: `${SYSTEM_CONFIG_I18N}.fields.keyStorePassword`,
  databaseUri: `${SYSTEM_CONFIG_I18N}.labels.mongoDatabaseUri`,
  cert: `${SYSTEM_CONFIG_I18N}.fields.pemCertificate`,
  privatky: `${SYSTEM_CONFIG_I18N}.fields.databaseKeystore`,
  dremDatabs: `${SYSTEM_CONFIG_I18N}.fields.dremioDatabaseUri`,
  userNam: `${SYSTEM_CONFIG_I18N}.fields.username`,
  dremiopPwd: `${SYSTEM_CONFIG_I18N}.fields.password`,
  source: `${SYSTEM_CONFIG_I18N}.fields.source`,
  ctlg: `${SYSTEM_CONFIG_I18N}.fields.catalog`,
  clectionFldMt: `${SYSTEM_CONFIG_I18N}.fields.collectionFieldMetadata`,
  AccKey: `${SYSTEM_CONFIG_I18N}.fields.accessKey`,
  SKey: `${SYSTEM_CONFIG_I18N}.fields.secretKey`,
  regn: `${SYSTEM_CONFIG_I18N}.fields.region`,
  bktname: `${SYSTEM_CONFIG_I18N}.fields.bucketName`,
  bucketPth: `${SYSTEM_CONFIG_I18N}.fields.bucketPath`,
  reportsBaseDir: `${SYSTEM_CONFIG_I18N}.fields.baseDirectory`,
  sftpHst: `${SYSTEM_CONFIG_I18N}.fields.host`,
  sftpPrt: `${SYSTEM_CONFIG_I18N}.fields.port`,
  rmDir: `${SYSTEM_CONFIG_I18N}.fields.remoteDirectory`,
  sftpUnam: `${SYSTEM_CONFIG_I18N}.fields.username`,
  sftpPwd: `${SYSTEM_CONFIG_I18N}.fields.password`,
  xlsxHeaderCount: `${SYSTEM_CONFIG_I18N}.labels.xlsxHeaderCount`,
  xlsxRowCount: `${SYSTEM_CONFIG_I18N}.labels.xlsxRowCount`,
  pdfHeaderCount: `${SYSTEM_CONFIG_I18N}.labels.pdfHeaderCount`,
  pdfRowCount: `${SYSTEM_CONFIG_I18N}.labels.pdfRowCount`,
  reptScp: `${SYSTEM_CONFIG_I18N}.labels.reportScope`,
  mrchEndPntApi: `${SYSTEM_CONFIG_I18N}.labels.merchantEndpoint`,
};

/** Translation keys of the reasons shown under a disabled "Next" button. */
export const NEXT_BLOCKED_KEYS = {
  fillIn: `${SYSTEM_CONFIG_I18N}.nextBlocked.fillIn`,
  fix: `${SYSTEM_CONFIG_I18N}.nextBlocked.fix`,
  listSeparator: `${SYSTEM_CONFIG_I18N}.nextBlocked.listSeparator`,
  testDatabase: `${SYSTEM_CONFIG_I18N}.nextBlocked.testDatabase`,
  uploadMetadata: `${SYSTEM_CONFIG_I18N}.nextBlocked.uploadMetadata`,
  reloadMetadata: `${SYSTEM_CONFIG_I18N}.nextBlocked.reloadMetadata`,
  selectStorage: `${SYSTEM_CONFIG_I18N}.nextBlocked.selectStorage`,
  testStorage: `${SYSTEM_CONFIG_I18N}.nextBlocked.testStorage`,
  selectFormat: `${SYSTEM_CONFIG_I18N}.nextBlocked.selectFormat`,
  generic: `${SYSTEM_CONFIG_I18N}.nextBlocked.generic`,
} as const;

/** Separator between several blocking reasons (a symbol, not text). */
export const NEXT_BLOCKED_REASON_SEPARATOR = ' · ';

/** Shown in the review summary for a value that is not set (a symbol, not text). */
export const EMPTY_VALUE = '—';

/** Format of the "draft saved at" time (passed to the `rouDate` pipe, follows the user's locale and timezone). */
export const SAVED_AT_TIME_FORMAT = 'shortTime';

/** Report formats a system configuration can enable (the code is the value sent to the backend). */
export const REPORT_TEMPLATE_OPTIONS: string[] = ['CSV', 'PDF', 'XLSX'];

/** Report scope codes; the label shown comes from {@link REPORT_SCOPE_LABEL_KEYS}. */
export const REPORT_SCOPES: string[] = ['PRODUCT', 'MERCHANT', 'BOTH'];

/** Report scope code -> translation key of its label. Unknown codes are shown as-is. */
export const REPORT_SCOPE_LABEL_KEYS: Record<string, string> = {
  PRODUCT: `${SYSTEM_CONFIG_I18N}.reportScopes.PRODUCT`,
  MERCHANT: `${SYSTEM_CONFIG_I18N}.reportScopes.MERCHANT`,
  BOTH: `${SYSTEM_CONFIG_I18N}.reportScopes.BOTH`,
};

/** Database provider codes offered in the data source step (product names, shown as-is). */
export const DATABASE_PROVIDERS: string[] = ['MONGO', 'DREMIO'];

/** A selectable storage provider card; the title and subtitle are translation keys. */
export interface StorageProviderOption extends StorageProvider {
  titleKey: string;
  subtitleKey: string;
}

/**
 * Storage providers a user can pick. Only CLOUD is offered (MOUNT "On Premise" and SFTP "Remote SFTP storage" are
 * disabled in the original), the sections of the other two stay in the template for configurations that carry them.
 */
export const STORAGE_PROVIDERS: StorageProviderOption[] = [
  {
    key: 'CLOUD',
    title: 'Cloud Storage',
    subtitle: 'AWS S3 cloud storage',
    titleKey: `${SYSTEM_CONFIG_I18N}.storage.providers.CLOUD.title`,
    subtitleKey: `${SYSTEM_CONFIG_I18N}.storage.providers.CLOUD.subtitle`,
    icon: 'bi bi-cloud',
    colorClass: 'cloud-theme',
  },
];

/** A selectable report format card (the title is the format code itself, the subtitle is translated). */
export interface ReportFormatOption {
  key: string;
  title: string;
  subtitleKey: string;
  icon: string;
}

export const REPORT_FORMATS: ReportFormatOption[] = [
  { key: 'XLSX', title: 'XLSX', subtitleKey: `${SYSTEM_CONFIG_I18N}.reportFormats.XLSX`, icon: 'bi bi-file-earmark-excel' },
  { key: 'CSV', title: 'CSV', subtitleKey: `${SYSTEM_CONFIG_I18N}.reportFormats.CSV`, icon: 'bi bi-file-earmark-spreadsheet' },
  { key: 'PDF', title: 'PDF', subtitleKey: `${SYSTEM_CONFIG_I18N}.reportFormats.PDF`, icon: 'bi bi-file-earmark-pdf' },
];

/** A report type card (the choice is hidden in the UI; the type is always sent as GENERAL). */
export interface ReportTypeOption {
  key: string;
  titleKey: string;
  subtitleKey: string;
  icon: string;
}

export const REPORT_TYPES: ReportTypeOption[] = [
  { key: 'GENERAL', titleKey: `${SYSTEM_CONFIG_I18N}.reportTypes.GENERAL.title`, subtitleKey: `${SYSTEM_CONFIG_I18N}.reportTypes.GENERAL.subtitle`, icon: 'bi bi-file-earmark-text' },
  { key: 'SUMMARY', titleKey: `${SYSTEM_CONFIG_I18N}.reportTypes.SUMMARY.title`, subtitleKey: `${SYSTEM_CONFIG_I18N}.reportTypes.SUMMARY.subtitle`, icon: 'bi bi-clipboard-data' },
  { key: 'DETAILED_SUMMARY', titleKey: `${SYSTEM_CONFIG_I18N}.reportTypes.DETAILED_SUMMARY.title`, subtitleKey: `${SYSTEM_CONFIG_I18N}.reportTypes.DETAILED_SUMMARY.subtitle`, icon: 'bi bi-journal-richtext' },
];

/** Number of wizard steps used for the progress percentage and the upper bound of "Next". */
export const SYSTEM_CONFIG_STEP_COUNT = 5;

/** Index of the last (review) step. */
export const REVIEW_STEP = 4;

/** Limits of the report size inputs, shown in the validation messages. */
export const REPORT_LIMITS = {
  xlsxHeaderMax: 300,
  xlsxRowMax: 1000000,
  pdfHeaderMax: 10,
  pdfRowMax: 50000,
} as const;

/** Display form of the row limits in the messages ("1,000,000"); numbers are not localised on purpose. */
export const REPORT_LIMIT_LABELS = {
  xlsxHeaderMax: '300',
  xlsxRowMax: '1,000,000',
  pdfHeaderMax: '10',
  pdfRowMax: '50,000',
} as const;

/**
 * Validation patterns of the form fields, exactly as the original template declared them in `pattern="..."`
 * attributes (the original product name pattern keeps its doubled backslashes: it matches letters only).
 */
export const SYSTEM_CONFIG_PATTERNS = {
  productName: '^(?!\\\\s+$)(?:[a-zA-Z](?!.*[\\\\s]{2})[a-zA-Z\\\\s]*)?$',
  keyStorePassword: '^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)[A-Za-z\\d@$!%*?&]{8,20}$',
  mongoUri: '^(mongodb(\\+srv)?):\\/\\/.+$',
  accessKey: '^[A-Z0-9]{16,20}$',
  secretKey: '^[A-Za-z0-9+/]{40}$',
  region: '^[a-z0-9\\-]+$',
  bucketName: '^[a-z0-9\\-]{3,63}$',
  bucketPath: '^[A-Za-z0-9_-]+/?$',
  host: '^[a-zA-Z0-9.-]+$',
  port: '^(6553[0-5]|655[0-2]\\d|65[0-4]\\d{2}|6[0-4]\\d{3}|[1-5]\\d{4}|\\d{1,4})$',
} as const;

/** Fields whose value is a secret: AES-GCM encrypted before save and decrypted after load. */
export const STORAGE_SECRET_FIELDS = ['accessKeyId', 'secretKey', 'sftpPassword'] as const;

/**
 * How many existing system configurations the picker reads per request to hide applications that already have one.
 * The list is served by the search API, which refuses a page size above 50 (Rider_SearchAPI ElasticConstants.MAX_PAGE_SIZE).
 */
export const SYSTEM_CONFIG_USED_PAGE_SIZE = 50;

/** At most this many pages are read for that purpose (so at most 500 configurations). */
export const SYSTEM_CONFIG_USED_MAX_PAGES = 10;

/** Translation keys of the application picker on step 1 (below `reports.systemConfig`). */
export const SYSTEM_CONFIG_APP_PICKER_KEYS = {
  placeholder: `${SYSTEM_CONFIG_I18N}.application.placeholder`,
  loading: `${SYSTEM_CONFIG_I18N}.application.loading`,
  error: `${SYSTEM_CONFIG_I18N}.application.error`,
  retry: `${SYSTEM_CONFIG_I18N}.application.retry`,
  emptyBefore: `${SYSTEM_CONFIG_I18N}.application.emptyBefore`,
  emptyLink: `${SYSTEM_CONFIG_I18N}.application.emptyLink`,
  emptyAfter: `${SYSTEM_CONFIG_I18N}.application.emptyAfter`,
  legacyWarning: `${SYSTEM_CONFIG_I18N}.application.legacyWarning`,
  hint: `${SYSTEM_CONFIG_I18N}.application.hint`,
  required: `${SYSTEM_CONFIG_I18N}.application.required`,
} as const;

/** Where "Access management > Applications" lives in the host app (Rider_Web); the picker's empty state links there. */
export const APPLICATIONS_ADMIN_ROUTE = '/access-management/applications';
