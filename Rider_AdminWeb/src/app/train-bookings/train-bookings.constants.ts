import { RouStatTone } from 'rou-shared-lib';

export interface StatusTab {
  /** Backend booking-status code used for filtering (never translated). */
  value: string;
  labelKey: string;
}

export const STATUS_TABS: StatusTab[] = [
  { value: 'ALL', labelKey: 'trainBookings.statusTabs.all' },
  { value: 'CONFIRMED', labelKey: 'trainBookings.statusTabs.confirmed' },
  { value: 'PAYMENT_PENDING', labelKey: 'trainBookings.statusTabs.pending' },
  { value: 'PAYMENT_FAILED', labelKey: 'trainBookings.statusTabs.failed' },
];

export const TRAIN_BOOKINGS_PAGE_SIZE_OPTIONS = [10, 20, 50, 100];

/** Placeholder for a missing value in a cell. */
export const TRAIN_BOOKINGS_NO_VALUE = '—';

/** IRCTC booking status codes the stat tiles count (API values, never translated). */
export const TRAIN_BOOKING_STATUS_CONFIRMED = 'CONFIRMED';
export const TRAIN_BOOKING_STATUS_PAYMENT_PENDING = 'PAYMENT_PENDING';
export const TRAIN_BOOKING_STATUS_PAYMENT_FAILED = 'PAYMENT_FAILED';

/** Columns of the booking history table (translation key of the heading; the cell text is built in the component). */
export const TRAIN_BOOKINGS_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'userId', labelKey: 'trainBookings.table.customer' },
  { key: 'trainNo', labelKey: 'trainBookings.table.train' },
  { key: 'journeyDate', labelKey: 'trainBookings.table.journey' },
  { key: 'pnrNumber', labelKey: 'trainBookings.table.pnr' },
  { key: 'irctcBookingStatus', labelKey: 'trainBookings.table.payment' },
  { key: 'totalFare', labelKey: 'trainBookings.table.amount' },
  { key: 'clientTransactionId', labelKey: 'trainBookings.table.transaction' },
];

/** Which headline figure each stat card shows above the table. */
export type TrainBookingsStatField = 'total' | 'confirmed' | 'pending' | 'revenue';

export const TRAIN_BOOKINGS_STAT_CARDS: readonly { field: TrainBookingsStatField; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'total', labelKey: 'trainBookings.stats.totalBookings', icon: 'bi-ticket-perforated-fill', tone: 'blue' },
  { field: 'confirmed', labelKey: 'trainBookings.stats.confirmed', icon: 'bi-check-circle-fill', tone: 'green' },
  { field: 'pending', labelKey: 'trainBookings.stats.pending', icon: 'bi-hourglass-split', tone: 'orange' },
  { field: 'revenue', labelKey: 'trainBookings.stats.revenueConfirmed', icon: 'bi-currency-rupee', tone: 'purple' },
];
