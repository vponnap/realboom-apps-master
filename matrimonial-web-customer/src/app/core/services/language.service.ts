import { DOCUMENT, Injectable, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouLanguage, RouLanguageProvider } from 'rou-shared-lib';
import { firstValueFrom } from 'rxjs';
import { API_LANGUAGE_BY_CODE, DEFAULT_LANGUAGE, LANGUAGE_STORAGE_KEY, SUPPORTED_LANGUAGES } from '../constants/language.constants';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';

/**
 * Owns the active UI language (ported from Rider_Web): which languages exist, which one is active, persisting the
 * choice, and keeping <html lang/dir> in sync (Arabic is RTL). `init()` runs once from an app initializer, so the
 * stored language's JSON is loaded before the first component renders. Also serves rou-shared-lib's language
 * switcher (ROU_LANGUAGE_PROVIDER).
 */
@Injectable({ providedIn: 'root' })
export class LanguageService implements RouLanguageProvider {
  private readonly translate = inject(TranslateService);
  private readonly document = inject(DOCUMENT);
  private readonly api = inject(ApiService);
  private readonly auth = inject(AuthService);

  readonly languages: readonly RouLanguage[] = SUPPORTED_LANGUAGES;

  get currentLanguage(): string {
    return this.translate.getCurrentLang() || DEFAULT_LANGUAGE;
  }

  get current(): RouLanguage {
    return this.find(this.currentLanguage) ?? SUPPORTED_LANGUAGES[0];
  }

  /** Called from the app initializer. Never rejects: falls back to English on any failure. */
  async init(): Promise<void> {
    const lang = this.resolve(this.readStored());
    this.applyDocumentAttributes(lang);
    try {
      await firstValueFrom(this.translate.use(lang));
    } catch (err) {
      console.warn(`[LanguageService] Failed to load "${lang}" translations; falling back to English.`, err);
      if (lang !== DEFAULT_LANGUAGE) {
        this.applyDocumentAttributes(DEFAULT_LANGUAGE);
        try {
          await firstValueFrom(this.translate.use(DEFAULT_LANGUAGE));
        } catch {
          /* Keys render as-is; nothing more we can do. */
        }
      }
    }
  }

  setLanguage(code: string): void {
    const lang = this.resolve(code);
    this.translate.use(lang);
    this.applyDocumentAttributes(lang);
    try {
      localStorage.setItem(LANGUAGE_STORAGE_KEY, lang);
    } catch {
      /* Storage unavailable (private mode etc.): the choice just won't persist. */
    }
    this.syncToApi(lang);
  }

  /**
   * Tells the API the member's language so emails and push messages follow it. Best effort: signed-out visitors have
   * nothing to sync, and a failure must never get in the way of changing the screen's language.
   */
  private syncToApi(lang: string): void {
    const code = API_LANGUAGE_BY_CODE[lang];
    if (!code || !this.auth.isAuthenticated()) return;
    this.api.put<void>('/account/language', { preferredLanguage: code }).subscribe({ error: () => undefined });
  }

  private find(code: string | null | undefined): RouLanguage | undefined {
    return SUPPORTED_LANGUAGES.find((l) => l.code === code);
  }

  private resolve(code: string | null | undefined): string {
    return this.find(code)?.code ?? DEFAULT_LANGUAGE;
  }

  private readStored(): string | null {
    try {
      return localStorage.getItem(LANGUAGE_STORAGE_KEY);
    } catch {
      return null;
    }
  }

  private applyDocumentAttributes(code: string): void {
    const root = this.document.documentElement;
    root.setAttribute('lang', code);
    root.setAttribute('dir', this.find(code)?.dir ?? 'ltr');
  }
}
