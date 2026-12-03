import { RouStatTone } from 'rou-shared-lib';

/** Rows the server returns at most for the stuck list. */
export const STUCK_LIST_LIMIT = 200;
export const STUCK_SEARCH_MAX_LENGTH = 100;
export const PERMISSION_REFUNDS = 'manage_train_refunds';

/** Headline tiles above the list: which figure each shows. */
export type StuckStatKind = 'count' | 'amount' | 'refundable';

export interface StuckStatCard {
  kind: StuckStatKind;
  labelKey: string;
  icon: string;
  tone: RouStatTone;
}

export const STUCK_STAT_CARDS: readonly StuckStatCard[] = [
  { kind: 'count', labelKey: 'adminTrainStuck.stats.count', icon: 'bi-exclamation-triangle-fill', tone: 'orange' },
  { kind: 'amount', labelKey: 'adminTrainStuck.stats.amount', icon: 'bi-currency-rupee', tone: 'purple' },
  { kind: 'refundable', labelKey: 'adminTrainStuck.stats.refundable', icon: 'bi-arrow-counterclockwise', tone: 'green' },
];

/** Columns of the stuck-payments list (`key` is the row field the cell is rendered from). */
export const STUCK_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'userName', labelKey: 'adminTrainStuck.columns.user' },
  { key: 'pnr', labelKey: 'adminTrainStuck.columns.booking' },
  { key: 'bookingDate', labelKey: 'adminTrainStuck.columns.bookedOn' },
  { key: 'amount', labelKey: 'adminTrainStuck.columns.amount' },
  { key: 'paymentStatus', labelKey: 'adminTrainStuck.columns.bookingStatus' },
  { key: 'transactionId', labelKey: 'adminTrainStuck.columns.transaction' },
];

/** Angular `formatDate` pattern of the "booked on" cell. */
export const STUCK_DATE_TIME_FORMAT = 'dd MMM yyyy, HH:mm';
/** Joins the two lines of a former two-line cell. */
export const STUCK_CELL_SEPARATOR = ' · ';
