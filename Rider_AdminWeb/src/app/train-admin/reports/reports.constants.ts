import { CsvReportKind, ReportGrouping } from './reports.models';

/** Server default look-back (AdminReportConstants.DEFAULT_RANGE_DAYS). */
export const DEFAULT_RANGE_DAYS = 30;
/** The server buckets monthly unless it is told "daily". */
export const DEFAULT_GROUPING: ReportGrouping = 'daily';
export const GROUPINGS: readonly ReportGrouping[] = ['daily', 'monthly'];

export const GROUPING_LABEL_KEYS: Readonly<Record<ReportGrouping, string>> = {
  daily: 'adminTrainReports.grouping.daily',
  monthly: 'adminTrainReports.grouping.monthly',
};

export const CSV_FALLBACK_NAMES: Readonly<Record<CsvReportKind, string>> = {
  tdr: 'tdr-report.csv',
  performance: 'performance-report.csv',
};

export const REPORTS_PATH = {
  tdr: 'tdr',
  performance: 'performance',
  classDistribution: 'train-class-distribution',
} as const;
