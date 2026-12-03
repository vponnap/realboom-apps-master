import { HttpBackend, HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { TranslateService, TranslationObject } from '@ngx-translate/core';

const FALLBACK_LANGUAGE = 'en';

/**
 * Merges AdminWeb's own translation files into the host's TranslateService.
 *
 * When AdminWeb runs as a federated remote inside Rider_Web it uses Rider_Web's TranslateService,
 * whose HTTP loader only reads Rider_Web's `assets/i18n/{lang}.json` -- so none of AdminWeb's keys
 * exist and every `| translate` falls back to showing the raw key. This service fetches AdminWeb's
 * files from the remote's own origin/path and merges them in, for the active language, the English
 * fallback, and every language the user switches to later. (AdminWeb's keys are namespaced so they
 * never collide with Rider_Web's; see CLAUDE.md.)
 *
 * Standalone (dev server, :4201) AdminWeb's own AppModule loader already serves these files, so
 * this is only started from AdminRemoteEntryModule.
 */
@Injectable({ providedIn: 'root' })
export class RemoteTranslationsService {
  private readonly translate = inject(TranslateService);
  // Bypasses interceptors: static JSON must not carry the auth header (same reason as the loader).
  private readonly http = new HttpClient(inject(HttpBackend));
  private readonly merged = new Set<string>();
  private started = false;

  start(): void {
    if (this.started) return;
    this.started = true;

    this.load(FALLBACK_LANGUAGE);
    const current = this.translate.getCurrentLang();
    if (current) this.load(current);
    this.translate.onLangChange.subscribe((event) => this.load(event.lang));
  }

  private load(lang: string): void {
    if (this.merged.has(lang)) return;
    this.merged.add(lang);
    // Resolved against this module's own URL, i.e. the remote's origin (e.g. /admin-remote/),
    // not the host page's.
    const url = new URL(`./assets/i18n/${lang}.json`, import.meta.url).href;
    this.http.get<TranslationObject>(url).subscribe({
      next: (translations) => this.translate.setTranslation(lang, translations, true),
      error: (err) => {
        this.merged.delete(lang);
        console.warn(`[RemoteTranslations] Could not load AdminWeb "${lang}" translations from ${url}`, err);
      },
    });
  }
}
