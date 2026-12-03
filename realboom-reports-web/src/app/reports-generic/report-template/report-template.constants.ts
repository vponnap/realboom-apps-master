import { REPORTS_HOST_BASE } from '../../core/constants/reports-access.constants';

/** Page orientations the PDF template accepts (backend codes, never translated). */
export const PAGE_ORIENTATIONS: readonly string[] = ['PORTRAIT', 'LANDSCAPE'];

/** Paper sizes the PDF template accepts (backend codes, never translated). */
export const PAGE_SIZES: readonly string[] = [
  'LETTER', 'LEGAL', 'A0', 'A1', 'A2', 'A3', 'A4', 'A5', 'A6', 'B0', 'B1', 'B2', 'B3', 'B4', 'B5', 'TABLOID', 'LEDGER',
];

/** Font families the report engine knows (backend codes, never translated). */
export const FONT_FAMILIES: readonly string[] = [
  'COURIER', 'COURIER_BOLD', 'COURIER_OBLIQUE', 'COURIER_BOLDOBLIQUE',
  'HELVETICA', 'HELVETICA_BOLD', 'HELVETICA_OBLIQUE', 'HELVETICA_BOLDOBLIQUE',
  'TIMES_ROMAN', 'TIMES_BOLD', 'TIMES_ITALIC', 'TIMES_BOLDITALIC',
  'SYMBOL', 'ZAPFDINGBATS',
];

/** Selectable font sizes (points). */
export const FONT_SIZES: readonly number[] = [6, 7, 8, 9, 10, 11, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30];

/** One border style: the backend code and the translation key of its label. */
export interface BorderStyleOption {
  readonly key: string;
  readonly labelKey: string;
}

/** Border styles of the table: the code goes to the backend, the label is shown through the key. */
export const BORDER_STYLE_OPTIONS: readonly BorderStyleOption[] = [
  { key: 'NONE', labelKey: 'reports.templates.borderStyles.none' },
  { key: 'SOLID', labelKey: 'reports.templates.borderStyles.solid' },
];

/** Report formats a template is saved for (backend codes). */
export const TEMPLATE_FORMAT_PDF = 'PDF';
export const TEMPLATE_FORMAT_XLSX = 'XLSX';

/** Initial header colour of the table (hex). */
export const DEFAULT_TABLE_HEADER_HEX = '#c8c814';

/** Name given to the generated preview workbook handed to the spreadsheet viewer. */
export const TEMPLATE_PREVIEW_FILE_NAME = 'FileGenerationPreview.xlsx';

/** Id of the element that hosts the spreadsheet preview (used by the XLSX tab of the form). */
export const TEMPLATE_EXCEL_CONTAINER_PREFIX = 'excel-preview-';

/** The template list, inside the mount prefix of Rider_Web. */
export const TEMPLATE_LIST_ROUTE: readonly string[] = ['/' + REPORTS_HOST_BASE, 'csearch', 'REPORTS_TEMPLATE'];

/** The template form, inside the mount prefix of Rider_Web (the id is appended). */
export const TEMPLATE_FORM_ROUTE_PREFIX = REPORTS_HOST_BASE + '/report-template/';

/** Translation keys of the toasts the template screens raise. */
export const TEMPLATE_TOAST_KEYS = {
  apiFailed: 'reports.templates.toasts.apiFailed',
  retrieve: 'reports.templates.toasts.retrieve',
  update: 'reports.templates.toasts.update',
  productNamesFailed: 'reports.templates.toasts.productNamesFailed',
  unexpectedError: 'reports.templates.toasts.unexpectedError',
  sheetReadFailed: 'reports.templates.toasts.sheetReadFailed',
} as const;
