import { RouStatTone } from 'rou-shared-lib';
import { StatusTone } from '../../shared/ui/ui.constants';
import { ReconciliationTab } from './reconciliation.models';

/** Tabs in display order. */
export const RECONCILIATION_TABS: readonly ReconciliationTab[] = ['pending', 'queue', 'unverified'];

/** IRCTC statuses the queue can be filtered by (the server matches any text; these are the ones that occur). */
export const QUEUE_IRCTC_STATUSES: readonly string[] = ['PENDING', 'SUCCESS', 'FAILED'];
export const QUEUE_DEFAULT_STATUS = 'PENDING';

export const QUEUE_PAGE_SIZES: readonly number[] = [10, 20, 50, 100, 200];
export const QUEUE_DEFAULT_PAGE_SIZE = 50;
/** The server clamps the queue page size to this. */
export const QUEUE_MAX_PAGE_SIZE = 200;

export const RECON_STATUS_MANUAL_REVIEW = 'MANUAL_REVIEW';

/** Auto-refresh of the overview (status + active tab). Stopped in ngOnDestroy and whenever the toggle is off. */
export const RECONCILIATION_REFRESH_MS = 30_000;
export const RECONCILIATION_AUTO_REFRESH_DEFAULT = false;

export const PERMISSION_CONFIG = 'manage_train_config';
export const PERMISSION_REFUNDS = 'manage_train_refunds';

export const OUTCOME_LABEL_KEYS: Readonly<Record<string, string>> = {
  CONFIRMED: 'adminTrainRecon.outcomes.CONFIRMED',
  FAILED: 'adminTrainRecon.outcomes.FAILED',
  STILL_PENDING: 'adminTrainRecon.outcomes.STILL_PENDING',
  MANUAL_REVIEW: 'adminTrainRecon.outcomes.MANUAL_REVIEW',
  ALREADY_SETTLED: 'adminTrainRecon.outcomes.ALREADY_SETTLED',
  NOT_FOUND: 'adminTrainRecon.outcomes.NOT_FOUND',
  CONFLICT: 'adminTrainRecon.outcomes.CONFLICT',
};

export const OUTCOME_TONES: Readonly<Record<string, StatusTone>> = {
  CONFIRMED: 'success',
  FAILED: 'danger',
  STILL_PENDING: 'warning',
  MANUAL_REVIEW: 'warning',
  ALREADY_SETTLED: 'info',
  NOT_FOUND: 'neutral',
  CONFLICT: 'danger',
};

export const RECON_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  PENDING: 'adminTrainRecon.reconStatus.PENDING',
  COMPLETED: 'adminTrainRecon.reconStatus.COMPLETED',
  MANUAL_REVIEW: 'adminTrainRecon.reconStatus.MANUAL_REVIEW',
};

export const RECON_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  PENDING: 'warning',
  COMPLETED: 'success',
  MANUAL_REVIEW: 'danger',
};

export const IRCTC_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  PENDING: 'warning',
  SUCCESS: 'success',
  FAILED: 'danger',
};

export const MS_PER_SECOND = 1000;

/** Stat cards: one per tab, counting what that tab's last response returned. */
export interface ReconStatCard {
  tab: ReconciliationTab;
  icon: string;
  tone: RouStatTone;
}

export const RECON_STAT_CARDS: readonly ReconStatCard[] = [
  { tab: 'pending', icon: 'bi-hourglass-split', tone: 'orange' },
  { tab: 'queue', icon: 'bi-list-check', tone: 'blue' },
  { tab: 'unverified', icon: 'bi-shield-exclamation', tone: 'purple' },
];

/** Shown in a stat card / tab count until that tab has been loaded once. */
export const RECON_COUNT_UNKNOWN = '—';

/** Column definition of a reconciliation table: `key` is the row field (or a virtual key when rendered). */
export interface ReconColumnDef {
  key: string;
  labelKey: string;
}

export const RECON_PENDING_COLUMNS: readonly ReconColumnDef[] = [
  { key: 'pnr', labelKey: 'adminTrainRecon.columns.pnr' },
  { key: 'capturedAt', labelKey: 'adminTrainRecon.columns.capturedAt' },
  { key: 'amount', labelKey: 'adminTrainRecon.columns.amount' },
];

export const RECON_QUEUE_COLUMNS: readonly ReconColumnDef[] = [
  { key: 'pnr', labelKey: 'adminTrainRecon.columns.booking' },
  { key: 'clientTxnId', labelKey: 'adminTrainRecon.columns.clientTxn' },
  { key: 'irctcStatus', labelKey: 'adminTrainRecon.columns.irctcStatus' },
  { key: 'reconciliationStatus', labelKey: 'adminTrainRecon.columns.reconStatus' },
  { key: 'attemptsCount', labelKey: 'adminTrainRecon.columns.attempts' },
  { key: 'lastCheckedAt', labelKey: 'adminTrainRecon.columns.lastChecked' },
  { key: 'nextCheckAt', labelKey: 'adminTrainRecon.columns.nextCheck' },
  { key: 'notes', labelKey: 'adminTrainRecon.columns.notes' },
  { key: 'refundFlaggedAt', labelKey: 'adminTrainRecon.columns.refundFlagged' },
];

export const RECON_UNVERIFIED_COLUMNS: readonly ReconColumnDef[] = [
  { key: 'bookingId', labelKey: 'adminTrainRecon.columns.booking' },
  { key: 'clientTxnId', labelKey: 'adminTrainRecon.columns.clientTxn' },
  { key: 'razorpayOrderId', labelKey: 'adminTrainRecon.columns.razorpayOrder' },
  { key: 'amount', labelKey: 'adminTrainRecon.columns.amount' },
  { key: 'createdAt', labelKey: 'adminTrainRecon.columns.createdAt' },
];

/** Date formats of the table cells (Angular `formatDate` patterns). */
export const RECON_DATE_TIME_FORMAT = 'dd MMM yyyy, HH:mm';
export const RECON_SHORT_DATE_TIME_FORMAT = 'dd MMM, HH:mm';
export const RECON_SHORT_DATE_FORMAT = 'dd MMM';

/** Joins the two lines of a former two-line cell (e.g. PNR and booking id). */
export const RECON_CELL_SEPARATOR = ' · ';

/** Empty-table message per tab. */
export const RECON_EMPTY_KEYS: Readonly<Record<ReconciliationTab, string>> = {
  pending: 'adminTrainRecon.pending.empty',
  queue: 'adminTrainRecon.queue.empty',
  unverified: 'adminTrainRecon.unverified.empty',
};
