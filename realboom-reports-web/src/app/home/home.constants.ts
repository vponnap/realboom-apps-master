/** Frequency the dashboard opens with (`frequencyEnum` of the stats calls). */
export const HOME_DEFAULT_FREQUENCY = 'LAST_7_DAYS';

/** Rows the recent-activity list asks the search for. */
export const HOME_ACTIVITY_PAGE_SIZE = 40;

/** Delivery statuses shown as delivered ("Successfully"); every other status is shown as failed. */
export const HOME_DELIVERY_STATUSES_OK: readonly string[] = ['SENT', 'UPLOADED'];

/** The report formats the dashboard counts, with the counter fields of the live-metrics answer and their translation keys. */
export const HOME_FORMATS = [
  { key: 'csv', generatedField: 'csvGeneratedCount', failedField: 'csvFailedCount', labelKey: 'reports.dashboard.cards.csvReports', shortLabelKey: 'reports.dashboard.home.formats.csv', icon: 'bi-filetype-csv' },
  { key: 'xlsx', generatedField: 'xlsxGeneratedCount', failedField: 'xlsxFailedCount', labelKey: 'reports.dashboard.cards.xlsxReports', shortLabelKey: 'reports.dashboard.home.formats.xlsx', icon: 'bi-filetype-xlsx' },
  { key: 'pdf', generatedField: 'pdfGeneratedCount', failedField: 'pdfFailedCount', labelKey: 'reports.dashboard.cards.pdfReports', shortLabelKey: 'reports.dashboard.home.formats.pdf', icon: 'bi-filetype-pdf' },
] as const;
