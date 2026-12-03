import { Inject, Injectable, InjectionToken } from '@angular/core';

export type ThemeId = 'light' | 'dark' | 'ocean' | 'forest';

export const THEME_STORAGE_KEY = new InjectionToken<string>('THEME_STORAGE_KEY');

@Injectable({ providedIn: 'root' })
export class ThemeService {
  private _theme: ThemeId = 'light';

  constructor(@Inject(THEME_STORAGE_KEY) private storageKey: string) {
    const saved = localStorage.getItem(this.storageKey) as ThemeId | null;
    if (saved && ['light', 'dark', 'ocean', 'forest'].includes(saved)) {
      this._theme = saved;
    } else {
      this._theme = window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
    }
    this.apply();
  }

  get currentTheme(): ThemeId {
    return this._theme;
  }

  get isDark(): boolean {
    return this._theme === 'dark';
  }

  /** Header toggle: flip between dark ↔ light (preserves other themes as light) */
  toggle(): void {
    this._theme = this._theme === 'dark' ? 'light' : 'dark';
    this.save();
  }

  setTheme(id: ThemeId): void {
    this._theme = id;
    this.save();
  }

  private save(): void {
    localStorage.setItem(this.storageKey, this._theme);
    this.apply();
  }

  private apply(): void {
    document.documentElement.setAttribute('data-theme', this._theme);
  }
}
