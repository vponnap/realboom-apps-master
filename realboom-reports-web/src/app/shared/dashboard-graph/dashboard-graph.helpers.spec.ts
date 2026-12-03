import { DASHBOARD_FREQUENCY_FILTERS } from './dashboard-graph.constants';
import { isDarkTheme } from './dashboard-graph.helpers';

describe('isDarkTheme', () => {
  it('recognises the values ThemeService emits and the original dark-theme value', () => {
    expect(isDarkTheme('dark_mode')).toBe(true);
    expect(isDarkTheme('dark-theme')).toBe(true);
    expect(isDarkTheme('light_mode')).toBe(false);
    expect(isDarkTheme(undefined)).toBe(false);
  });
});

describe('DASHBOARD_FREQUENCY_FILTERS', () => {
  it('keeps the original frequency codes, each with a translation key', () => {
    expect(DASHBOARD_FREQUENCY_FILTERS.map((f) => f.key)).toEqual(['LAST_24_HOURS', 'LAST_7_DAYS', 'CURRENT_MONTH', 'LAST_30_DAYS', 'CURRENT_YEAR']);
    for (const f of DASHBOARD_FREQUENCY_FILTERS) expect(f.labelKey.startsWith('reports.dashboard.filters.')).toBe(true);
  });
});
