import { Injectable } from '@angular/core';
import {
  LUCKYSHEET_ASSET_DIR,
  LUCKYSHEET_ELEMENT_ATTRIBUTE,
  LUCKYSHEET_SCRIPTS,
  LUCKYSHEET_STYLES,
} from './luckysheet-loader.constants';

/** The part of the Luckysheet global the reports screens use. */
export interface LuckysheetApi {
  create(options: Record<string, unknown>): void;
  destroy?: () => void;
}

/** `window` with the optional Luckysheet global. */
export type LuckysheetWindow = Window & { luckysheet?: LuckysheetApi };

/**
 * Loads Luckysheet on demand (see luckysheet-loader.constants.ts for why it is not an angular.json script). The
 * promise is shared, a failed load can be retried, and the stylesheets are removed again with {@link release}.
 */
@Injectable({ providedIn: 'root' })
export class LuckysheetLoaderService {
  private loading: Promise<LuckysheetApi> | null = null;

  /** Resolves with the Luckysheet global once its stylesheets and scripts are on the page. */
  load(): Promise<LuckysheetApi> {
    const existing = (window as LuckysheetWindow).luckysheet;
    if (existing) {
      if (!document.querySelector(`link[${LUCKYSHEET_ELEMENT_ATTRIBUTE}]`)) {
        const base = new URL(LUCKYSHEET_ASSET_DIR, import.meta.url).toString();
        LUCKYSHEET_STYLES.forEach((path) => this.addStyle(base + path));
      }
      return Promise.resolve(existing);
    }
    if (!this.loading) {
      this.loading = this.addAll().catch((error: unknown) => {
        this.loading = null;
        throw error;
      });
    }
    return this.loading;
  }

  /** Removes the stylesheets the loader added (the scripts stay: they only define globals). */
  release(): void {
    document
      .querySelectorAll(`link[${LUCKYSHEET_ELEMENT_ATTRIBUTE}]`)
      .forEach((element) => element.remove());
    this.loading = null;
  }

  private async addAll(): Promise<LuckysheetApi> {
    const base = new URL(LUCKYSHEET_ASSET_DIR, import.meta.url).toString();
    LUCKYSHEET_STYLES.forEach((path) => this.addStyle(base + path));
    for (const path of LUCKYSHEET_SCRIPTS) {
      await this.addScript(base + path);
    }
    const luckysheet = (window as LuckysheetWindow).luckysheet;
    if (!luckysheet) {
      throw new Error('Luckysheet did not register itself');
    }
    return luckysheet;
  }

  private addStyle(href: string): void {
    const link = document.createElement('link');
    link.rel = 'stylesheet';
    link.href = href;
    link.setAttribute(LUCKYSHEET_ELEMENT_ATTRIBUTE, '');
    document.head.appendChild(link);
  }

  private addScript(src: string): Promise<void> {
    return new Promise<void>((resolve, reject) => {
      const script = document.createElement('script');
      script.src = src;
      script.async = false;
      script.setAttribute(LUCKYSHEET_ELEMENT_ATTRIBUTE, '');
      script.onload = () => resolve();
      script.onerror = () => reject(new Error(`Could not load ${src}`));
      document.head.appendChild(script);
    });
  }
}
