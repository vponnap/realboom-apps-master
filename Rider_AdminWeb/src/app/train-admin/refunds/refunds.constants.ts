import { RouStatTone } from 'rou-shared-lib';
import { StatusTone } from '../../shared/ui/ui.constants';
import { RefundActionMode } from './refunds.models';

/** Rows the server returns at most for the refunds and stuck lists. */
export const REFUND_LIST_LIMIT = 200;

/** Refund-status filter options; the empty value means all. */
export const REFUND_STATUS_FILTERS: readonly string[] = ['NONE', 'PENDING', 'PROCESSING', 'REFUNDED', 'FAILED'];

export const REFUND_STATUS_REFUNDED = 'REFUNDED';

/** Result statuses of a manual refund call. */
export const REFUND_RESULT_LABEL_KEYS: Readonly<Record<string, string>> = {
  REFUNDED: 'adminTrainRefunds.results.REFUNDED',
  PROCESSING: 'adminTrainRefunds.results.PROCESSING',
  ALREADY_REFUNDED: 'adminTrainRefunds.results.ALREADY_REFUNDED',
};

export const REFUND_RESULT_TONES: Readonly<Record<string, StatusTone>> = {
  REFUNDED: 'success',
  PROCESSING: 'info',
  ALREADY_REFUNDED: 'info',
};

/** Confirm-dialog keys per refund mode. */
export const REFUND_CONFIRM_KEYS: Readonly<Record<RefundActionMode, { title: string; message: string }>> = {
  payment: { title: 'adminTrainRefunds.confirm.payment.title', message: 'adminTrainRefunds.confirm.payment.message' },
  cancellation: {
    title: 'adminTrainRefunds.confirm.cancellation.title',
    message: 'adminTrainRefunds.confirm.cancellation.message',
  },
};

export const PERMISSION_REFUNDS = 'manage_train_refunds';

/** Client-side search over the fetched list: columns searched. */
export const REFUND_SEARCH_MAX_LENGTH = 100;

/** Stat cards above the list; `status` is a refund status, `flagged` counts rows with a refund flag, `total` is every loaded row. */
export interface RefundStatCard {
  id: string;
  labelKey: string;
  icon: string;
  tone: RouStatTone;
  status?: string;
  kind?: 'total' | 'flagged';
}

export const REFUND_STAT_CARDS: readonly RefundStatCard[] = [
  { id: 'total', kind: 'total', labelKey: 'adminTrainRefunds.stats.total', icon: 'bi-cash-coin', tone: 'blue' },
  { id: 'PENDING', status: 'PENDING', labelKey: 'adminTrainBookings.enums.refund.PENDING', icon: 'bi-hourglass-split', tone: 'orange' },
  { id: 'PROCESSING', status: 'PROCESSING', labelKey: 'adminTrainBookings.enums.refund.PROCESSING', icon: 'bi-arrow-repeat', tone: 'purple' },
  { id: 'REFUNDED', status: 'REFUNDED', labelKey: 'adminTrainBookings.enums.refund.REFUNDED', icon: 'bi-check-circle-fill', tone: 'green' },
  { id: 'FAILED', status: 'FAILED', labelKey: 'adminTrainBookings.enums.refund.FAILED', icon: 'bi-x-octagon-fill', tone: 'orange' },
  { id: 'flagged', kind: 'flagged', labelKey: 'adminTrainRefunds.filters.flagged', icon: 'bi-flag-fill', tone: 'purple' },
];

/** Columns of the refunds list (`key` is the row field the cell is rendered from). */
export const REFUND_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'userName', labelKey: 'adminTrainRefunds.columns.user' },
  { key: 'pnr', labelKey: 'adminTrainRefunds.columns.booking' },
  { key: 'bookingDate', labelKey: 'adminTrainRefunds.columns.bookedOn' },
  { key: 'amount', labelKey: 'adminTrainRefunds.columns.amount' },
  { key: 'refundStatus', labelKey: 'adminTrainRefunds.columns.refundStatus' },
  { key: 'refundAmount', labelKey: 'adminTrainRefunds.columns.refundAmount' },
  { key: 'refundedAmount', labelKey: 'adminTrainRefunds.columns.refundedAmount' },
];

/** Date pattern of the "booked on" / "refunded on" cells. */
export const REFUND_DATE_FORMAT = 'dd MMM yyyy';
/** Joins the two lines of a former two-line cell. */
export const REFUND_CELL_SEPARATOR = ' · ';

/** In-page detail cards: which `adminTrainRefunds.fields.*` rows go in which card. */
export interface RefundDetailSectionDef {
  titleKey: string;
  icon: string;
  fields: readonly string[];
}

export const REFUND_DETAIL_SECTIONS: readonly RefundDetailSectionDef[] = [
  {
    titleKey: 'adminTrainRefunds.sections.booking',
    icon: 'bi-ticket-perforated',
    fields: ['pnr', 'bookingId', 'user', 'amount', 'paymentStatus', 'bookingStatus'].map((f) => `adminTrainRefunds.fields.${f}`),
  },
  {
    titleKey: 'adminTrainRefunds.sections.refund',
    icon: 'bi-arrow-counterclockwise',
    fields: ['refundStatus', 'refundEligible', 'refundAmount', 'refundedAmount', 'refundedOn', 'flaggedAt', 'failureReason'].map(
      (f) => `adminTrainRefunds.fields.${f}`,
    ),
  },
  {
    titleKey: 'adminTrainRefunds.sections.gateway',
    icon: 'bi-credit-card-2-front',
    fields: ['razorpayPayment', 'razorpayRefund'].map((f) => `adminTrainRefunds.fields.${f}`),
  },
];
