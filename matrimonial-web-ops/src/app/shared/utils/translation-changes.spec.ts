import { Subject } from 'rxjs';
import { TranslateService } from '@ngx-translate/core';
import { describe, expect, it, vi } from 'vitest';

import { translateOrFallback, translationChanges } from './translation-changes';

describe('translationChanges', () => {
  it('emits on language, bundle and fallback changes', () => {
    const lang = new Subject<unknown>();
    const bundle = new Subject<unknown>();
    const fallback = new Subject<unknown>();
    const translate = {
      onLangChange: lang,
      onTranslationChange: bundle,
      onFallbackLangChange: fallback,
    } as unknown as TranslateService;
    const seen = vi.fn();
    const sub = translationChanges(translate).subscribe(seen);
    lang.next({});
    bundle.next({});
    fallback.next({});
    expect(seen).toHaveBeenCalledTimes(3);
    expect(seen).toHaveBeenCalledWith(undefined);
    sub.unsubscribe();
  });
});

describe('translateOrFallback', () => {
  const translate = { instant: (key: string) => (key === 'known' ? 'Known' : key) } as unknown as TranslateService;

  it('returns the translation when the key exists', () => {
    expect(translateOrFallback(translate, 'known', 'RAW')).toBe('Known');
  });

  it('returns the fallback when the bundle has no such key', () => {
    expect(translateOrFallback(translate, 'missing', 'RAW')).toBe('RAW');
  });

  it('returns the fallback when no key is given', () => {
    expect(translateOrFallback(translate, undefined, 'RAW')).toBe('RAW');
  });
});
