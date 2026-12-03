import { StatusTone } from '../../shared/ui/ui.constants';

/** Tone per booking display status (codes are shown as sent when not listed). */
export const TDR_BOOKING_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  Confirmed: 'success',
  Pending: 'warning',
  Failed: 'danger',
  Cancelled: 'neutral',
};

export const TDR_BOOKING_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  Confirmed: 'adminTrainTdr.status.confirmed',
  Pending: 'adminTrainTdr.status.pending',
  Failed: 'adminTrainTdr.status.failed',
  Cancelled: 'adminTrainTdr.status.cancelled',
};

/** Refund status codes as sent by the refund engine are shown as-is with a tone; unknown codes are neutral. */
export const TDR_REFUND_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  PENDING: 'warning',
  PROCESSING: 'info',
  REFUNDED: 'success',
  PROCESSED: 'success',
  FAILED: 'danger',
};

/** The server caps the list at 200 rows; the screen says so when it is reached. */
export const TDR_LIST_LIMIT = 200;

/** TDR filing statuses the server filters on; the code is also the tone key. */
export const TDR_FILING_STATUSES: readonly string[] = ['TDR_PENDING_VERIFICATION', 'FILED', 'REJECTED', 'MANUAL_REVIEW'];

export const TDR_FILING_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  TDR_PENDING_VERIFICATION: 'warning',
  FILED: 'success',
  REJECTED: 'danger',
  MANUAL_REVIEW: 'info',
};

export const TDR_FILING_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  TDR_PENDING_VERIFICATION: 'adminTrainTdr.filings.status.TDR_PENDING_VERIFICATION',
  FILED: 'adminTrainTdr.filings.status.FILED',
  REJECTED: 'adminTrainTdr.filings.status.REJECTED',
  MANUAL_REVIEW: 'adminTrainTdr.filings.status.MANUAL_REVIEW',
};

/** Columns of the bookings-awaiting-TDR list (`key` is the row field the cell is rendered from). */
export const TDR_BOOKING_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'pnr', labelKey: 'adminTrainTdr.cols.pnr' },
  { key: 'userName', labelKey: 'adminTrainTdr.cols.user' },
  { key: 'bookingDate', labelKey: 'adminTrainTdr.cols.booked' },
  { key: 'amount', labelKey: 'adminTrainTdr.cols.amount' },
  { key: 'bookingStatus', labelKey: 'adminTrainTdr.cols.bookingStatus' },
  { key: 'refundStatus', labelKey: 'adminTrainTdr.cols.refundStatus' },
];

/** Columns of the filed-TDR-requests list. */
export const TDR_FILING_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'tdrReference', labelKey: 'adminTrainTdr.filings.cols.reference' },
  { key: 'clientTxnId', labelKey: 'adminTrainTdr.filings.cols.booking' },
  { key: 'reasonIndex', labelKey: 'adminTrainTdr.filings.cols.reason' },
  { key: 'remarks', labelKey: 'adminTrainTdr.filings.cols.remarks' },
  { key: 'status', labelKey: 'adminTrainTdr.filings.cols.status' },
  { key: 'refundAmount', labelKey: 'adminTrainTdr.filings.cols.refund' },
  { key: 'filedBy', labelKey: 'adminTrainTdr.filings.cols.filedBy' },
  { key: 'createdAt', labelKey: 'adminTrainTdr.filings.cols.filedOn' },
];

/** Angular `formatDate` pattern of the date-time cells. */
export const TDR_DATE_TIME_FORMAT = 'medium';
