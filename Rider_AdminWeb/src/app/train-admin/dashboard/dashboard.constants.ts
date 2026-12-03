import { StatusTone } from '../../shared/ui/ui.constants';
import { DashboardMetrics, DashboardPeriod, NumericMetricKey } from './dashboard.models';

export const DASHBOARD_PERIODS: readonly DashboardPeriod[] = ['7d', '30d', '90d'];
export const DEFAULT_DASHBOARD_PERIOD: DashboardPeriod = '7d';
/** The revenue bars always show the last seven days. */
export const REVENUE_BARS_PERIOD: DashboardPeriod = '7d';

export type MetricFormat = 'number' | 'currency' | 'percent';
export type MetricTone = 'success' | 'info' | 'warning' | 'danger';

export interface MetricDefinition {
  key: keyof DashboardMetrics;
  /** Matching `*Delta` field, when the metric has one. */
  deltaKey?: NumericMetricKey;
  labelKey: string;
  hintKey: string;
  format: MetricFormat;
  tone: MetricTone;
  /** bootstrap-icons class shown in the stat card's gradient tile. */
  icon: string;
}

/** Gradient tile modifier (`wk-stat__icon--*` from the workspace kit) per metric tone. */
export const METRIC_TONE_ICON_CLASS: Readonly<Record<MetricTone, string>> = {
  success: 'wk-stat__icon--green',
  info: 'wk-stat__icon--blue',
  warning: 'wk-stat__icon--orange',
  danger: 'wk-stat__icon--red',
};

const NS = 'adminTrainDashboard.metrics';

export const METRIC_DEFINITIONS: readonly MetricDefinition[] = [
  { key: 'bookingsToday', deltaKey: 'bookingsTodayDelta', labelKey: `${NS}.bookingsToday.label`, hintKey: `${NS}.bookingsToday.hint`, format: 'number', tone: 'success', icon: 'bi-ticket-perforated-fill' },
  { key: 'revenueToday', deltaKey: 'revenueTodayDelta', labelKey: `${NS}.revenueToday.label`, hintKey: `${NS}.revenueToday.hint`, format: 'currency', tone: 'info', icon: 'bi-currency-rupee' },
  { key: 'activeUsers', deltaKey: 'activeUsersDelta', labelKey: `${NS}.activeUsers.label`, hintKey: `${NS}.activeUsers.hint`, format: 'number', tone: 'success', icon: 'bi-people-fill' },
  { key: 'successRate', deltaKey: 'successRateDelta', labelKey: `${NS}.successRate.label`, hintKey: `${NS}.successRate.hint`, format: 'percent', tone: 'warning', icon: 'bi-graph-up-arrow' },
  { key: 'pendingBookings', labelKey: `${NS}.pendingBookings.label`, hintKey: `${NS}.pendingBookings.hint`, format: 'number', tone: 'danger', icon: 'bi-hourglass-split' },
  { key: 'failedBookings', labelKey: `${NS}.failedBookings.label`, hintKey: `${NS}.failedBookings.hint`, format: 'number', tone: 'info', icon: 'bi-x-octagon-fill' },
  { key: 'refundsToday', labelKey: `${NS}.refundsToday.label`, hintKey: `${NS}.refundsToday.hint`, format: 'number', tone: 'warning', icon: 'bi-arrow-counterclockwise' },
  { key: 'pendingTdrs', labelKey: `${NS}.pendingTdrs.label`, hintKey: `${NS}.pendingTdrs.hint`, format: 'number', tone: 'warning', icon: 'bi-file-earmark-text-fill' },
];

/** Colour per booking display status; unknown statuses cycle through {@link FALLBACK_STATUS_COLORS}. */
export const STATUS_COLORS: Readonly<Record<string, string>> = {
  Confirmed: '#2e9e6b',
  Pending: '#e0a526',
  Failed: '#d64545',
  Cancelled: '#8a94a6',
};
export const FALLBACK_STATUS_COLORS: readonly string[] = ['#4f7cf0', '#9b6bd6', '#2aa6b8', '#c76b98'];

export const STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  Confirmed: 'adminTrainDashboard.status.confirmed',
  Pending: 'adminTrainDashboard.status.pending',
  Failed: 'adminTrainDashboard.status.failed',
  Cancelled: 'adminTrainDashboard.status.cancelled',
};

export const STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  Confirmed: 'success',
  Pending: 'warning',
  Failed: 'danger',
  Cancelled: 'neutral',
};

/** Payment status tones (codes are shown as sent when not listed). */
export const PAYMENT_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  Paid: 'success',
  Success: 'success',
  Captured: 'success',
  Pending: 'warning',
  Failed: 'danger',
  Refunded: 'info',
};

/** Columns of the recent-activity table (headings are translation keys; cell text is rendered by the screen). */
export const RECENT_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'pnr', labelKey: 'adminTrainDashboard.recent.pnr' },
  { key: 'userName', labelKey: 'adminTrainDashboard.recent.user' },
  { key: 'trainNumber', labelKey: 'adminTrainDashboard.recent.train' },
  { key: 'from', labelKey: 'adminTrainDashboard.recent.route' },
  { key: 'amount', labelKey: 'adminTrainDashboard.recent.amount' },
  { key: 'paymentStatus', labelKey: 'adminTrainDashboard.recent.payment' },
  { key: 'bookingStatus', labelKey: 'adminTrainDashboard.recent.booking' },
];

/** Geometry of the small SVG charts (viewBox units). */
export const CHART_WIDTH = 300;
export const CHART_HEIGHT = 120;
export const CHART_PADDING = 8;
export const BAR_FILL_RATIO = 0.6;
