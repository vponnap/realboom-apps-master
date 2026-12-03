import { StatusTone } from '../../shared/ui/ui.constants';
import { ReportJobFormat, ReportJobKind } from './report-jobs.models';

/** How often a list that still has queued or running jobs refreshes itself. */
export const REPORT_JOB_POLL_MS = 5000;

export const REPORT_JOB_KINDS: readonly ReportJobKind[] = ['tdr', 'performance', 'class_distribution'];
export const REPORT_JOB_FORMATS: readonly ReportJobFormat[] = ['csv', 'json'];

export const REPORT_JOB_DEFAULT_KIND: ReportJobKind = 'tdr';
export const REPORT_JOB_DEFAULT_FORMAT: ReportJobFormat = 'csv';

/** Translation key per report kind; fall back to the raw code when absent. */
export const REPORT_JOB_KIND_LABEL_KEYS: Readonly<Record<string, string>> = {
  tdr: 'adminTrainReportJobs.kinds.tdr',
  performance: 'adminTrainReportJobs.kinds.performance',
  class_distribution: 'adminTrainReportJobs.kinds.classDistribution',
};

/** Tone per job status. */
export const REPORT_JOB_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  QUEUED: 'info',
  RUNNING: 'info',
  COMPLETED: 'success',
  FAILED: 'danger',
  EXPIRED: 'neutral',
};

/** Translation key per job status; fall back to the raw code when absent. */
export const REPORT_JOB_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  QUEUED: 'adminTrainReportJobs.status.queued',
  RUNNING: 'adminTrainReportJobs.status.running',
  COMPLETED: 'adminTrainReportJobs.status.completed',
  FAILED: 'adminTrainReportJobs.status.failed',
  EXPIRED: 'adminTrainReportJobs.status.expired',
};

/** Statuses of a job that is still waiting or running. */
export const REPORT_JOB_ACTIVE_STATUSES: readonly string[] = ['QUEUED', 'RUNNING'];

/** Saved file name when the server sends none. */
export const REPORT_JOB_FALLBACK_FILE_NAME = 'train-report';

/** Columns of the exports list (`key` is the row field the cell is rendered from). */
export const REPORT_JOB_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'kind', labelKey: 'adminTrainReportJobs.cols.report' },
  { key: 'format', labelKey: 'adminTrainReportJobs.cols.format' },
  { key: 'from_date', labelKey: 'adminTrainReportJobs.cols.period' },
  { key: 'status', labelKey: 'adminTrainReportJobs.cols.status' },
  { key: 'requested_at', labelKey: 'adminTrainReportJobs.cols.requested' },
  { key: 'expires_at', labelKey: 'adminTrainReportJobs.cols.expires' },
  { key: 'size_bytes', labelKey: 'adminTrainReportJobs.cols.size' },
];

/** Angular `formatDate` patterns of the list cells. */
export const REPORT_JOB_DATE_FORMAT = 'mediumDate';
export const REPORT_JOB_DATE_TIME_FORMAT = 'medium';
/** Joins the two dates of the period cell and the status with its failure reason. */
export const REPORT_JOB_PERIOD_SEPARATOR = ' – ';
export const REPORT_JOB_CELL_SEPARATOR = ' · ';
