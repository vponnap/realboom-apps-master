import { DARK_THEME_VALUES } from './dashboard-graph.constants';

/** True when a `ThemeService.theme$` value names a dark theme. */
export function isDarkTheme(theme: unknown): boolean {
  return typeof theme === 'string' && DARK_THEME_VALUES.includes(theme);
}
