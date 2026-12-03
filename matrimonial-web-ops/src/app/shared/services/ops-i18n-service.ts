import { Injectable, OnDestroy, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Subscription } from 'rxjs';

import {
  OPS_DEFAULT_LANGUAGE,
  OPS_LANGUAGE_STORAGE_KEY,
  OPS_SUPPORTED_LANGUAGES,
  OPS_TRANSLATION_LOADERS,
  OpsLanguage,
} from '../i18n/ops-i18n.constants';

/**
 * Merges the portal's own translations into the app-wide TranslateService. Inside Rider_Web that is
 * the host's instance (shared as a federation singleton): the host owns the language switch and its
 * own keys, the portal only adds its `matrimonyOps.*` namespace for the active language (and the
 * English fallback). Standalone it also picks the stored language, since there is no host to do it.
 */
@Injectable({ providedIn: 'root' })
export class OpsI18nService implements OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly loaded = new Set<OpsLanguage>();
  private subscription?: Subscription;

  /** Idempotent: safe to call from every entry point (remote shell, standalone bootstrap). */
  async start(): Promise<void> {
    if (!this.subscription) {
      this.subscription = this.translate.onLangChange.subscribe((event) => {
        void this.ensureLoaded(event.lang);
      });
    }
    await this.ensureLoaded(OPS_DEFAULT_LANGUAGE);
    const active = this.resolve(this.translate.getCurrentLang() || this.readStoredLanguage());
    await this.ensureLoaded(active);
    if (!this.translate.getCurrentLang()) {
      this.translate.use(active);
    }
  }

  ngOnDestroy(): void {
    this.subscription?.unsubscribe();
  }

  private async ensureLoaded(code: string): Promise<void> {
    const lang = this.resolve(code);
    if (this.loaded.has(lang)) return;
    try {
      const bundle = await OPS_TRANSLATION_LOADERS[lang]();
      this.translate.setTranslation(lang, bundle.default, true);
      this.loaded.add(lang);
    } catch (err) {
      console.warn(`[OpsI18n] Could not load "${lang}" translations; keys fall back to English.`, err);
    }
  }

  private resolve(code: string | null | undefined): OpsLanguage {
    return (OPS_SUPPORTED_LANGUAGES as readonly string[]).includes(code ?? '')
      ? (code as OpsLanguage)
      : OPS_DEFAULT_LANGUAGE;
  }

  private readStoredLanguage(): string | null {
    try {
      return localStorage.getItem(OPS_LANGUAGE_STORAGE_KEY);
    } catch {
      return null;
    }
  }
}
