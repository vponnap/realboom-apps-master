import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { throwError, of } from 'rxjs';
import { vi } from 'vitest';
import { DEFAULT_LANGUAGE, LANGUAGE_STORAGE_KEY } from '../constants/language.constants';
import { LanguageService } from './language.service';

describe('LanguageService failures', () => {
  let use: ReturnType<typeof vi.fn>;
  let service: LanguageService;

  beforeEach(() => {
    localStorage.clear();
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    use = vi.fn(() => of({}));
    TestBed.configureTestingModule({ providers: [{ provide: TranslateService, useValue: { use, getCurrentLang: () => 'ta' } }] });
    service = TestBed.inject(LanguageService);
  });
  afterEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
  });

  it('reports the current language and its descriptor', () => {
    expect(service.currentLanguage).toBe('ta');
    expect(service.current.code).toBe('ta');
  });

  it('falls back to English when the stored language bundle cannot be loaded', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'hi');
    use.mockImplementationOnce(() => throwError(() => new Error('404')));
    await service.init();
    expect(use).toHaveBeenLastCalledWith(DEFAULT_LANGUAGE);
    expect(document.documentElement.getAttribute('lang')).toBe(DEFAULT_LANGUAGE);
    expect(document.documentElement.getAttribute('dir')).toBe('ltr');
  });

  it('gives up quietly when even English cannot be loaded', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'hi');
    use.mockImplementation(() => throwError(() => new Error('down')));
    await expect(service.init()).resolves.toBeUndefined();
  });

  it('does not retry English when English itself failed', async () => {
    use.mockImplementation(() => throwError(() => new Error('down')));
    await service.init();
    expect(use).toHaveBeenCalledTimes(1);
  });

  it('survives unavailable storage on read and write', async () => {
    const get = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    await service.init();
    expect(use).toHaveBeenCalledWith(DEFAULT_LANGUAGE);
    get.mockRestore();
    const set = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    service.setLanguage('ta');
    expect(use).toHaveBeenLastCalledWith('ta');
    set.mockRestore();
  });
});
