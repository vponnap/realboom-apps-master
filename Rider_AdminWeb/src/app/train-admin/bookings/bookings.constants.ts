import { RouStatTone } from 'rou-shared-lib';
import { StatusTone } from '../../shared/ui/ui.constants';
import { BookingActionState, BookingFilter, BookingStatusCounts, BookingTab } from './bookings.models';

/**
 * Admin cancel-on-behalf (cancellation-charges preview and cancel). The endpoints exist in Rider_TrainService
 * (`/admin/bookings/{id}/cancel`, `/cancellation-charges`); switch off to hide the UI if the gateway privilege is
 * not deployed yet.
 */
export const ADMIN_CANCEL_ENABLED = true;

export const BOOKING_TABS: readonly BookingTab[] = ['All', 'Confirmed', 'Pending', 'Failed', 'Cancelled'];

export const BOOKING_PAGE_SIZES: readonly number[] = [10, 20, 50, 100];
export const BOOKING_DEFAULT_PAGE_SIZE = 10;

export const SEARCH_DEBOUNCE_MS = 300;
export const SEARCH_MAX_LENGTH = 100;
export const REASON_MAX_LENGTH = 500;

/** Number of passenger flags in a cancel token (`YNNNNN`). */
export const PSGN_TOKEN_LENGTH = 6;
export const PSGN_YES = 'Y';
export const PSGN_NO = 'N';

/** Travel classes offered in the filter (codes, not translated). */
export const BOOKING_CLASS_OPTIONS: readonly string[] = ['1A', '2A', '3A', '3E', 'SL', 'CC', 'EC', 'EA', 'EV', 'VC', '2S'];

/** Payment-status filter values (the display labels the server returns and filters on). */
export const BOOKING_PAYMENT_STATUS_OPTIONS: readonly string[] = ['Paid', 'Failed', 'Refunded', 'Pending'];
export const FILTER_ALL = 'All';

export const EMPTY_BOOKING_FILTER: BookingFilter = {
  status: 'All',
  query: '',
  fromDate: '',
  toDate: '',
  travelClass: '',
  paymentStatus: '',
};

export const EMPTY_STATUS_COUNTS: BookingStatusCounts = { All: 0, Confirmed: 0, Pending: 0, Failed: 0, Cancelled: 0 };

export const BOOKING_EXPORT_FALLBACK_NAME = 'bookings.csv';
export const TICKET_FALLBACK_NAME = 'ticket.pdf';

/** Fare-breakdown rows whose label matches are the totals shown in the footer instead. */
export const FARE_TOTAL_LABEL_PATTERN = /net payable|amount paid|total/i;

export const BOOKING_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  Confirmed: 'success',
  Pending: 'warning',
  Failed: 'danger',
  Cancelled: 'neutral',
};

export const BOOKING_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  All: 'adminTrainBookings.enums.status.All',
  Confirmed: 'adminTrainBookings.enums.status.Confirmed',
  Pending: 'adminTrainBookings.enums.status.Pending',
  Failed: 'adminTrainBookings.enums.status.Failed',
  Cancelled: 'adminTrainBookings.enums.status.Cancelled',
};

export const PAYMENT_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  Paid: 'success',
  Pending: 'warning',
  Failed: 'danger',
  Refunded: 'info',
};

export const PAYMENT_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  Paid: 'adminTrainBookings.enums.payment.Paid',
  Pending: 'adminTrainBookings.enums.payment.Pending',
  Failed: 'adminTrainBookings.enums.payment.Failed',
  Refunded: 'adminTrainBookings.enums.payment.Refunded',
};

export const REFUND_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  NONE: 'neutral',
  PENDING: 'warning',
  PROCESSING: 'info',
  REFUNDED: 'success',
  FAILED: 'danger',
};

export const REFUND_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  NONE: 'adminTrainBookings.enums.refund.NONE',
  PENDING: 'adminTrainBookings.enums.refund.PENDING',
  PROCESSING: 'adminTrainBookings.enums.refund.PROCESSING',
  REFUNDED: 'adminTrainBookings.enums.refund.REFUNDED',
  FAILED: 'adminTrainBookings.enums.refund.FAILED',
};

/** Passenger statuses as IRCTC sends them (CNF is shown as Confirmed). */
export const PASSENGER_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  CNF: 'success',
  CONFIRMED: 'success',
  RAC: 'warning',
  WL: 'warning',
  CAN: 'neutral',
  CANCELLED: 'neutral',
};

export const PASSENGER_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  CNF: 'adminTrainBookings.enums.status.Confirmed',
  CONFIRMED: 'adminTrainBookings.enums.status.Confirmed',
  CAN: 'adminTrainBookings.enums.status.Cancelled',
  CANCELLED: 'adminTrainBookings.enums.status.Cancelled',
};

/** Reconciliation outcome codes returned by the booking "reconcile now" action. */
export const RECONCILE_RESULT_LABEL_KEYS: Readonly<Record<string, string>> = {
  CONFIRMED: 'adminTrainRecon.outcomes.CONFIRMED',
  FAILED: 'adminTrainRecon.outcomes.FAILED',
  STILL_PENDING: 'adminTrainRecon.outcomes.STILL_PENDING',
  MANUAL_REVIEW: 'adminTrainRecon.outcomes.MANUAL_REVIEW',
  ALREADY_SETTLED: 'adminTrainRecon.outcomes.ALREADY_SETTLED',
  NOT_FOUND: 'adminTrainRecon.outcomes.NOT_FOUND',
  CONFLICT: 'adminTrainRecon.outcomes.CONFLICT',
};

/** Permission needed for money-moving and cancel actions. */
export const PERMISSION_REFUNDS = 'manage_train_refunds';

/** `status` the cancel call answers (HTTP 202) while IRCTC has not confirmed the cancellation yet. */
export const CANCEL_PENDING_STATUS = 'PENDING_VERIFICATION';

export const CURRENCY_CODE = 'INR';
export const MONEY_LOCALE = 'en-IN';

/** Stat cards above the list: one per status tab (counts come from the list response). */
export interface BookingStatCard {
  tab: BookingTab;
  labelKey: string;
  icon: string;
  tone: RouStatTone;
}

export const BOOKING_STAT_CARDS: readonly BookingStatCard[] = [
  { tab: 'All', labelKey: 'adminTrainBookings.stats.total', icon: 'bi-ticket-perforated-fill', tone: 'blue' },
  { tab: 'Confirmed', labelKey: 'adminTrainBookings.enums.status.Confirmed', icon: 'bi-check-circle-fill', tone: 'green' },
  { tab: 'Pending', labelKey: 'adminTrainBookings.enums.status.Pending', icon: 'bi-hourglass-split', tone: 'orange' },
  { tab: 'Failed', labelKey: 'adminTrainBookings.enums.status.Failed', icon: 'bi-x-octagon-fill', tone: 'purple' },
  { tab: 'Cancelled', labelKey: 'adminTrainBookings.enums.status.Cancelled', icon: 'bi-slash-circle-fill', tone: 'blue' },
];

/** Columns of the bookings list; the status column is only shown on the "All" tab. */
export const BOOKING_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'userName', labelKey: 'adminTrainBookings.columns.user' },
  { key: 'route', labelKey: 'adminTrainBookings.columns.route' },
  { key: 'trainNumber', labelKey: 'adminTrainBookings.columns.train' },
  { key: 'journeyDate', labelKey: 'adminTrainBookings.columns.journey' },
  { key: 'travelClass', labelKey: 'adminTrainBookings.columns.class' },
  { key: 'pnr', labelKey: 'adminTrainBookings.columns.booking' },
  { key: 'amount', labelKey: 'adminTrainBookings.columns.amount' },
  { key: 'paymentStatus', labelKey: 'adminTrainBookings.columns.payment' },
];
export const BOOKING_STATUS_COLUMN: { key: string; labelKey: string } = { key: 'bookingStatus', labelKey: 'adminTrainBookings.columns.status' };

/** Columns of the passenger list in the booking detail. */
export const PASSENGER_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'name', labelKey: 'adminTrainBookings.fields.name' },
  { key: 'age', labelKey: 'adminTrainBookings.passengerCols.age' },
  { key: 'gender', labelKey: 'adminTrainBookings.passengerCols.gender' },
  { key: 'berth', labelKey: 'adminTrainBookings.passengerCols.berth' },
  { key: 'seat', labelKey: 'adminTrainBookings.passengerCols.seat' },
  { key: 'idType', labelKey: 'adminTrainBookings.passengerCols.idType' },
  { key: 'status', labelKey: 'adminTrainBookings.columns.status' },
];

export const BOOKING_JOURNEY_DATE_FORMAT = 'dd MMM yyyy';

/** Default (nothing possible) action state of a booking detail. */
export const NO_BOOKING_ACTIONS: BookingActionState = {
  refundCancelled: false,
  refundPayment: false,
  syncRefund: false,
  reconcile: false,
  cancel: false,
  ticket: false,
};
