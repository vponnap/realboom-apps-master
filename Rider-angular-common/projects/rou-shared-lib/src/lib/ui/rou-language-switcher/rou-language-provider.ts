import { InjectionToken } from '@angular/core';

export interface RouLanguage {
  /** ISO 639-1 code, e.g. "en", "hi", "ar". */
  code: string;
  /** Name in the language itself, as shown in the switcher. */
  nativeName: string;
  dir: 'ltr' | 'rtl';
}

/**
 * What RouLanguageSwitcher needs from the app: the available languages, which one is active and
 * how to switch. The library has no translation dependency, so the app provides its own language
 * service under ROU_LANGUAGE_PROVIDER (e.g. `{ provide: ROU_LANGUAGE_PROVIDER, useExisting: LanguageService }`).
 */
export interface RouLanguageProvider {
  readonly languages: readonly RouLanguage[];
  /** Code of the active language. */
  readonly currentLanguage: string;
  /** The active language entry. */
  readonly current: RouLanguage;
  setLanguage(code: string): void;
}

export const ROU_LANGUAGE_PROVIDER = new InjectionToken<RouLanguageProvider>('ROU_LANGUAGE_PROVIDER');
