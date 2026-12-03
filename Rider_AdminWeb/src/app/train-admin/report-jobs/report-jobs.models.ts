import { ReportGrouping } from '../reports/reports.models';

/** Reports Rider_TrainService can generate as a background job. */
export type ReportJobKind = 'tdr' | 'performance' | 'class_distribution';
export type ReportJobFormat = 'csv' | 'json';

/** Lifecycle: QUEUED, RUNNING, then COMPLETED or FAILED, and EXPIRED once the stored result is deleted. */
export type ReportJobStatus = 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'EXPIRED';

/** Row of GET /train/admin/reports/jobs (snake_case, as the server sends it). File contents are never part of it. */
export interface ReportJob {
  id: number;
  kind: string;
  format: string;
  status: ReportJobStatus | string;
  from_date: string;
  to_date: string;
  grouping: string;
  requested_at: string;
  started_at: string | null;
  completed_at: string | null;
  expires_at: string | null;
  file_name: string | null;
  size_bytes: number | null;
  failure_reason: string | null;
}

/** Body of POST /train/admin/reports/jobs. */
export interface SubmitReportJob {
  kind: ReportJobKind;
  format: ReportJobFormat;
  /** yyyy-MM-dd */
  from_date: string;
  /** yyyy-MM-dd */
  to_date: string;
  grouping: ReportGrouping;
}
