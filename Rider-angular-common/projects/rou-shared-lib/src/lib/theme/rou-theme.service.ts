import { Inject, Injectable, InjectionToken, Optional } from '@angular/core';

export type RouThemeId =
  | 'light' | 'dark' | 'ocean' | 'forest'
  | 'royal' | 'rose' | 'sunset' | 'arctic'
  | 'graphite' | 'obsidian' | 'indigo'
  | 'pasupu' | 'pasupu-dark';

export const ROU_THEME_IDS: readonly RouThemeId[] = [
  'light', 'dark', 'ocean', 'forest',
  'royal', 'rose', 'sunset', 'arctic',
  'graphite', 'obsidian', 'indigo',
  'pasupu', 'pasupu-dark',
];

/** Themes with a dark surface. They share the dark-mode rules in theme/styles.scss, keyed off
 *  <html data-theme-mode="dark">. */
export const ROU_DARK_THEME_IDS: readonly RouThemeId[] = ['dark', 'graphite', 'obsidian', 'indigo', 'pasupu-dark'];

/** localStorage key the selected theme is saved under -- provide per app to keep an app's
 *  existing saved choice (defaults to 'bestride_theme'). */
export const ROU_THEME_STORAGE_KEY = new InjectionToken<string>('ROU_THEME_STORAGE_KEY');

/** The pair of themes an app starts with and its header toggle flips between: one light, one dark. */
export interface RouDefaultThemes {
  light: RouThemeId;
  dark: RouThemeId;
}

/** Themes used when an app provides no ROU_DEFAULT_THEMES: the classic pair. */
export const ROU_CLASSIC_THEMES: RouDefaultThemes = { light: 'light', dark: 'dark' };

/** Optional per app: the light and dark theme a visitor with no saved choice gets (the OS dark-mode preference picks which),
 *  and the two the header toggle flips between. */
export const ROU_DEFAULT_THEMES = new InjectionToken<RouDefaultThemes>('ROU_DEFAULT_THEMES');

/**
 * Runtime theme switcher for rou-shared-lib's theme/styles.scss: sets
 * <html data-theme="light|dark|ocean|forest|royal|rose|sunset|arctic|graphite|obsidian|indigo|pasupu|pasupu-dark">, which the stylesheet's [data-theme] blocks key
 * off. Remembers the choice in localStorage; first visit follows the OS dark-mode preference, using the app's own default pair
 * (ROU_DEFAULT_THEMES) when it provides one.
 */
@Injectable({ providedIn: 'root' })
export class RouThemeService {
  private _theme: RouThemeId = 'light';
  private readonly storageKey: string;
  private readonly defaults: RouDefaultThemes;

  constructor(
    @Optional() @Inject(ROU_THEME_STORAGE_KEY) storageKey: string | null,
    @Optional() @Inject(ROU_DEFAULT_THEMES) defaults: RouDefaultThemes | null = null,
  ) {
    this.storageKey = storageKey || 'bestride_theme';
    this.defaults = defaults ?? ROU_CLASSIC_THEMES;
    const saved = this.read();
    if (saved && ROU_THEME_IDS.includes(saved)) {
      this._theme = saved;
    } else {
      const osDark = typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-color-scheme: dark)').matches;
      this._theme = osDark ? this.defaults.dark : this.defaults.light;
    }
    this.apply();
  }

  get currentTheme(): RouThemeId {
    return this._theme;
  }

  get isDark(): boolean {
    return ROU_DARK_THEME_IDS.includes(this._theme);
  }

  /** Header toggle: flips dark <-> light (any light variant counts as light), to the app's default pair. */
  toggle(): void {
    this.setTheme(this.isDark ? this.defaults.light : this.defaults.dark);
  }

  setTheme(id: RouThemeId): void {
    this._theme = id;
    try {
      localStorage.setItem(this.storageKey, id);
    } catch {
      /* storage unavailable -- theme still applies for this session */
    }
    this.apply();
  }

  private read(): RouThemeId | null {
    try {
      return localStorage.getItem(this.storageKey) as RouThemeId | null;
    } catch {
      return null;
    }
  }

  private apply(): void {
    if (typeof document !== 'undefined') {
      document.documentElement.setAttribute('data-theme', this._theme);
      document.documentElement.setAttribute('data-theme-mode', this.isDark ? 'dark' : 'light');
    }
  }
}
