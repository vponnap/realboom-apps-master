// Theme now comes from rou-shared-lib (BEST RIDE theme shared with Rider_Web); these aliases keep
// existing imports of ThemeService / ThemeId working. Storage key stays 'bestride_theme' (the
// library default), so saved choices carry over.
export { RouThemeService as ThemeService } from 'rou-shared-lib';
export type { RouThemeId as ThemeId } from 'rou-shared-lib';
