/** Report formats the preview distinguishes (backend codes). */
export const PREVIEW_FORMAT_PDF = 'PDF';
export const PREVIEW_FORMAT_XLSX = 'XLSX';
export const PREVIEW_FORMAT_CSV = 'CSV';

/** Id of the element Luckysheet draws into. */
export const PREVIEW_CONTAINER_ID = 'report-preview-sheet';

/** How often the preview waits for the container and the Luckysheet global (ms). */
export const PREVIEW_POLL_MS = 100;

/** Name handed to the spreadsheet reader for the downloaded workbook. */
export const PREVIEW_EXCEL_FILE_NAME = 'ReportPreview.xlsx';

/** Translation keys of the texts the preview raises or shows from TypeScript. */
export const PREVIEW_TOAST_KEYS = {
  defaultTitle: 'reports.preview.defaultTitle',
  previewFailed: 'reports.preview.toasts.previewFailed',
  detailsMissing: 'reports.preview.toasts.detailsMissing',
  noFile: 'reports.preview.toasts.noFile',
  retrieve: 'reports.preview.toasts.retrieve',
  loaded: 'reports.preview.toasts.loaded',
  apiFailed: 'reports.preview.toasts.apiFailed',
  loadFailed: 'reports.preview.toasts.loadFailed',
  unexpectedResponse: 'reports.preview.toasts.unexpectedResponse',
  fetchFileFailed: 'reports.preview.toasts.fetchFileFailed',
  excelReadFailed: 'reports.preview.toasts.excelReadFailed',
  csvEmpty: 'reports.preview.toasts.csvEmpty',
  csvSheetName: 'reports.preview.sheetNames.csv',
  excelSheetName: 'reports.preview.sheetNames.excel',
} as const;
