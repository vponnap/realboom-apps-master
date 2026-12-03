import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { DOCUMENT } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LANGUAGE_STORAGE_KEY, SUPPORTED_LANGUAGES } from '../constants/language.constants';
import { LanguageService } from './language.service';

describe('LanguageService init and state', () => {
  let use: ReturnType<typeof vi.fn>;
  let current: string;
  let service: LanguageService;
  let root: HTMLElement;

  beforeEach(() => {
    localStorage.clear();
    current = '';
    use = vi.fn((l: string) => of({ l }));
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: TranslateService, useValue: { use, getCurrentLang: () => current } },
      ],
    });
    service = TestBed.inject(LanguageService);
    root = TestBed.inject(DOCUMENT).documentElement;
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
  });
  afterEach(() => vi.restoreAllMocks());

  it('lists the supported languages', () => {
    expect(service.languages).toBe(SUPPORTED_LANGUAGES);
  });

  it('defaults to English before anything is chosen', () => {
    expect(service.currentLanguage).toBe('en');
    expect(service.current.code).toBe('en');
  });

  it('reports the active language, and English for an unknown one', () => {
    current = 'ta';
    expect(service.current.nativeName).toBe('தமிழ்');
    current = 'xx';
    expect(service.current.code).toBe('en');
  });

  it('init loads the stored language and sets lang and dir', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    await service.init();
    expect(use).toHaveBeenCalledWith('ar');
    expect(root.getAttribute('lang')).toBe('ar');
    expect(root.getAttribute('dir')).toBe('rtl');
  });

  it('init ignores an unsupported stored language', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'zz');
    await service.init();
    expect(use).toHaveBeenCalledWith('en');
  });

  it('init falls back to English when the language file fails', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'hi');
    use.mockImplementationOnce(() => throwError(() => new Error('404')));
    await service.init();
    expect(use).toHaveBeenLastCalledWith('en');
    expect(root.getAttribute('lang')).toBe('en');
  });

  it('init survives even English failing', async () => {
    use.mockImplementation(() => throwError(() => new Error('404')));
    await expect(service.init()).resolves.toBeUndefined();
  });

  it('init with unreadable storage uses English', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    await service.init();
    expect(use).toHaveBeenCalledWith('en');
  });

  it('setLanguage switches, persists and sets the direction', () => {
    service.setLanguage('ar');
    expect(use).toHaveBeenCalledWith('ar');
    expect(localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('ar');
    expect(root.getAttribute('dir')).toBe('rtl');
  });

  it('setLanguage still switches when storage is blocked, and maps unknown codes to English', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    expect(() => service.setLanguage('nope')).not.toThrow();
    expect(use).toHaveBeenCalledWith('en');
  });
});
