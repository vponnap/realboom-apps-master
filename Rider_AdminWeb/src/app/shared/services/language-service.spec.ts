import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { DEFAULT_LANGUAGE, LANGUAGE_STORAGE_KEY, LanguageService, SUPPORTED_LANGUAGES } from './language-service';

describe('LanguageService', () => {
  let current: string | undefined;
  let use: ReturnType<typeof vi.fn>;

  function create(): LanguageService {
    TestBed.configureTestingModule({
      providers: [{ provide: TranslateService, useValue: { getCurrentLang: () => current, use } }],
    });
    return TestBed.inject(LanguageService);
  }

  beforeEach(() => {
    localStorage.clear();
    current = undefined;
    use = vi.fn(() => of({}));
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
  });

  afterEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
    document.documentElement.removeAttribute('lang');
    document.documentElement.removeAttribute('dir');
  });

  it('lists the supported languages and marks Arabic right-to-left', () => {
    const s = create();
    expect(s.languages).toBe(SUPPORTED_LANGUAGES);
    expect(SUPPORTED_LANGUAGES.filter((l) => l.dir === 'rtl').map((l) => l.code)).toEqual(['ar']);
  });

  it('is English when no language is active, and finds the active one otherwise', () => {
    const s = create();
    expect(s.currentLanguage).toBe(DEFAULT_LANGUAGE);
    expect(s.current.code).toBe('en');
    current = 'ta';
    expect(s.current.code).toBe('ta');
    current = 'xx';
    expect(s.current.code).toBe('en');
  });

  it('starts in the stored language and sets the document attributes', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    await create().init();
    expect(use).toHaveBeenCalledWith('ar');
    expect(document.documentElement.getAttribute('lang')).toBe('ar');
    expect(document.documentElement.getAttribute('dir')).toBe('rtl');
  });

  it('starts in English for nothing stored or an unknown stored language', async () => {
    await create().init();
    expect(use).toHaveBeenLastCalledWith('en');
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'zz');
    await TestBed.inject(LanguageService).init();
    expect(use).toHaveBeenLastCalledWith('en');
    expect(document.documentElement.getAttribute('dir')).toBe('ltr');
  });

  it('falls back to English, and to nothing, when loading fails', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'hi');
    use.mockReturnValueOnce(throwError(() => new Error('404'))).mockReturnValueOnce(of({}));
    await create().init();
    expect(use).toHaveBeenNthCalledWith(2, 'en');
    expect(document.documentElement.getAttribute('lang')).toBe('en');

    use.mockReset();
    use.mockReturnValue(throwError(() => new Error('down')));
    await expect(TestBed.inject(LanguageService).init()).resolves.toBeUndefined();
    expect(use).toHaveBeenCalledTimes(2);
  });

  it('does not retry English when English itself fails', async () => {
    use.mockReturnValue(throwError(() => new Error('down')));
    await create().init();
    expect(use).toHaveBeenCalledTimes(1);
  });

  it('switches language, remembers it, and normalises unknown codes to English', () => {
    const s = create();
    s.setLanguage('kn');
    expect(use).toHaveBeenCalledWith('kn');
    expect(localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('kn');
    expect(document.documentElement.getAttribute('lang')).toBe('kn');
    s.setLanguage('nope');
    expect(use).toHaveBeenLastCalledWith('en');
  });

  it('still switches when storage is unavailable', () => {
    const s = create();
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('denied');
    });
    expect(() => s.setLanguage('ml')).not.toThrow();
    expect(use).toHaveBeenCalledWith('ml');
  });

  it('starts in English when storage cannot be read', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('denied');
    });
    await create().init();
    expect(use).toHaveBeenCalledWith('en');
  });
});
