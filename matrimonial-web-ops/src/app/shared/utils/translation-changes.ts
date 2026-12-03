import { TranslateService } from '@ngx-translate/core';
import { Observable, map, merge } from 'rxjs';

/**
 * Emits whenever the active language or a loaded bundle changes. Screens that build
 * `rou-common-table` column headings in TypeScript (the table takes ready-made strings) rebuild
 * them on each emission so a language switch - or a bundle that finishes loading after the screen
 * opened - is reflected without reloading.
 */
export function translationChanges(translate: TranslateService): Observable<void> {
  return merge(translate.onLangChange, translate.onTranslationChange, translate.onFallbackLangChange).pipe(
    map(() => undefined),
  );
}

/**
 * Translates `key` when the active language has it and returns `fallback` (typically the raw API code)
 * otherwise, so an unknown enum value is still shown rather than a key path.
 */
export function translateOrFallback(translate: TranslateService, key: string | undefined, fallback: string): string {
  if (!key) return fallback;
  const value = translate.instant(key);
  return value === key ? fallback : value;
}
