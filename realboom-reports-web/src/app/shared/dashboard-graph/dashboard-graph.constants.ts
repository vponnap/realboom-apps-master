/** Frequency choices of the dashboard (key is sent to the API as `frequencyEnum`; the label is a translation key). */
export interface DashboardFilterOption {
  readonly key: string;
  readonly labelKey: string;
}

export const DASHBOARD_FREQUENCY_FILTERS: readonly DashboardFilterOption[] = [
  { key: 'LAST_24_HOURS', labelKey: 'reports.dashboard.filters.currentDay' },
  { key: 'LAST_7_DAYS', labelKey: 'reports.dashboard.filters.last7Days' },
  { key: 'CURRENT_MONTH', labelKey: 'reports.dashboard.filters.currentMonth' },
  { key: 'LAST_30_DAYS', labelKey: 'reports.dashboard.filters.last30Days' },
  { key: 'CURRENT_YEAR', labelKey: 'reports.dashboard.filters.currentYear' },
];

/** Report-format choices of the "reports engine" chart (codes, shown as they are). */
export const DASHBOARD_REPORT_FORMAT_FILTERS: readonly { readonly key: string; readonly label: string }[] = [
  { key: 'CSV', label: 'CSV' },
  { key: 'PDF', label: 'PDF' },
  { key: 'XLSX', label: 'XLSX' },
];

/** Values `ThemeService.theme$` emits that mean a dark UI (`dark-theme` is the original app's own value). */
export const DARK_THEME_VALUES: readonly string[] = ['dark_mode', 'dark-theme'];
