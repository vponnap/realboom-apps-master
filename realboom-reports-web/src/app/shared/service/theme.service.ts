import { DOCUMENT } from '@angular/common';
import { Injectable, OnDestroy, inject } from '@angular/core';
import { BehaviorSubject } from 'rxjs';

/** The two values the original theme service emitted on `theme$`. */
export type ReportsThemeMode = 'light_mode' | 'dark_mode';

/**
 * Adapter for the original theme service. The theme belongs to Rider_Web (rou-shared-lib's RouThemeService sets
 * `<html data-theme-mode="light|dark">`); this only exposes the same `theme$` stream by watching that attribute, so the
 * copied chart component keeps re-rendering when the host switches theme.
 */
@Injectable({
  providedIn: 'root'
})
export class ThemeService implements OnDestroy {
  private readonly root = inject(DOCUMENT).documentElement;
  private readonly themeSubject = new BehaviorSubject<ReportsThemeMode>(this.read());
  readonly theme$ = this.themeSubject.asObservable();
  private readonly observer: MutationObserver | null;

  constructor() {
    this.observer = typeof MutationObserver === 'undefined' ? null : new MutationObserver(() => {
      const mode = this.read();
      if (mode !== this.themeSubject.value) this.themeSubject.next(mode);
    });
    this.observer?.observe(this.root, { attributes: true, attributeFilter: ['data-theme-mode'] });
  }

  /** Current mode, `light_mode` or `dark_mode`. */
  get themeType(): ReportsThemeMode {
    return this.themeSubject.value;
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
  }

  private read(): ReportsThemeMode {
    return this.root.getAttribute('data-theme-mode') === 'dark' ? 'dark_mode' : 'light_mode';
  }
}
