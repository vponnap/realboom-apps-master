import { RouAmount } from 'rou-shared-lib';
/** Wire shapes of GET /train/admin/dashboard/summary and /chart (Rider_TrainService TrainDashboard*Response). */

export type DashboardPeriod = '7d' | '30d' | '90d';

/** Headline numbers; every `*Delta` is a percentage change against yesterday. Revenue is a `{ code, value }` amount. */
export interface DashboardMetrics {
  bookingsToday: number;
  bookingsTodayDelta: number;
  revenueToday: RouAmount | null;
  revenueTodayDelta: number;
  activeUsers: number;
  activeUsersDelta: number;
  successRate: number;
  successRateDelta: number;
  pendingBookings: number;
  failedBookings: number;
  refundsToday: number;
  pendingTdrs: number;
}

/** The metrics that are plain numbers (counts, rates, deltas), i.e. every metric except the revenue amount. */
export type NumericMetricKey = { [K in keyof DashboardMetrics]: DashboardMetrics[K] extends number ? K : never }[keyof DashboardMetrics];

export interface DashboardStatusSlice {
  /** Display status (Confirmed, Pending, Failed, Cancelled; other values are shown as sent). */
  name: string;
  value: number;
}

/** Recent booking row. Only the fields the table shows are modelled; user names are blank until a user directory ships. */
export interface DashboardRecentBooking {
  id: string;
  pnr: string | null;
  userName: string | null;
  userPhone: string | null;
  userId: string | null;
  trainNumber: string | null;
  trainName: string | null;
  journeyDate: string | null;
  from: string | null;
  fromName: string | null;
  to: string | null;
  toName: string | null;
  travelClass: string | null;
  amount: RouAmount | null;
  paymentStatus: string | null;
  bookingStatus: string | null;
  bookingDate: string | null;
}

export interface DashboardSummary {
  metrics: DashboardMetrics;
  statusDistribution: DashboardStatusSlice[];
  recentActivity: DashboardRecentBooking[];
}

export interface DashboardTrendPoint {
  /** Weekday name (7d) or day/month label. */
  day: string;
  bookings: number;
  revenue: RouAmount | null;
}

export interface DashboardChart {
  bookingTrend: DashboardTrendPoint[];
}

/** One plotted point of the small SVG charts. */
export interface ChartPoint {
  label: string;
  value: number;
}
