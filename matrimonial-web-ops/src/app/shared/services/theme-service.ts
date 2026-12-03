// Theme switching is the shared library's: the host (Rider_Web) sets <html data-theme> and the portal's design
// tokens follow it (see styles/_ops-theme.scss). Standalone, RouThemeService themes <html> itself.
export { RouThemeService as ThemeService } from 'rou-shared-lib';
