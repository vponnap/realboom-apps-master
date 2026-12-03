import { Injectable, OnDestroy, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Subscription } from 'rxjs';
import {
  REPORTS_DEFAULT_LANGUAGE,
  REPORTS_SUPPORTED_LANGUAGES,
  REPORTS_TRANSLATION_LOADERS,
  ReportsLanguage,
} from './reports-remote.constants';

/**
 * Adds the portal's translations (the `reports` namespace) to the host's TranslateService, which Rider_Web shares as a
 * federation singleton. The host owns the language switch; this only loads the matching bundle (and the English
 * fallback) on demand.
 */
@Injectable({ providedIn: 'root' })
export class ReportsI18nService implements OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly loaded = new Set<ReportsLanguage>();
  private subscription?: Subscription;

  /** Idempotent: safe to call every time the portal opens. */
  async start(): Promise<void> {
    this.subscription ??= this.translate.onLangChange.subscribe((event) => {
      void this.ensureLoaded(event.lang);
    });
    await this.ensureLoaded(REPORTS_DEFAULT_LANGUAGE);
    await this.ensureLoaded(this.translate.getCurrentLang());
  }

  ngOnDestroy(): void {
    this.subscription?.unsubscribe();
  }

  private async ensureLoaded(code: string | null | undefined): Promise<void> {
    const lang = this.resolve(code);
    if (this.loaded.has(lang)) return;
    try {
      const bundle = await REPORTS_TRANSLATION_LOADERS[lang]();
      this.translate.setTranslation(lang, bundle.default, true);
      this.loaded.add(lang);
    } catch (err) {
      console.warn(`[ReportsI18n] Could not load "${lang}" translations; keys fall back to English.`, err);
    }
  }

  private resolve(code: string | null | undefined): ReportsLanguage {
    return (REPORTS_SUPPORTED_LANGUAGES as readonly string[]).includes(code ?? '')
      ? (code as ReportsLanguage)
      : REPORTS_DEFAULT_LANGUAGE;
  }
}
