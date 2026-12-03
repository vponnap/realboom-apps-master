import { RouAmount } from 'rou-shared-lib';
/** Wire shapes of /train/admin/reports/* (snake_case where the server uses it). */

export type ReportGrouping = 'daily' | 'monthly';
export type CsvReportKind = 'tdr' | 'performance';

export interface ReportQuery {
  /** yyyy-MM-dd */
  from: string;
  /** yyyy-MM-dd */
  to: string;
  grouping: ReportGrouping;
}

export interface ReportPeriod {
  from: string;
  to: string;
}

export interface TdrReport {
  period: ReportPeriod;
  summary: { total_cancelled: number; refund_processed: number; pending_refund: number; total_refund_value: RouAmount | null };
  timeSeries: { period: string; cancelled: number; refunded: number }[];
  byClass: { travel_class: string; cancelled_count: number; refund_value: RouAmount | null }[];
}

export interface PerformanceReport {
  period: ReportPeriod;
  summary: { total_bookings: number; auto_confirm_rate: number; cancellation_rate: number; refund_completion_rate: number };
  timeSeries: { period: string; auto_confirm_sla: number; refund_sla: number }[];
}

export interface ClassDistribution {
  period: ReportPeriod;
  rows: { class_code: string; name: string; bookings: number; revenue: RouAmount | null }[];
}

/** Load state of one report block. */
export interface BlockState<T> {
  loading: boolean;
  error: string;
  data: T | null;
}
