import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { OPS_LANGUAGE_STORAGE_KEY, OPS_TRANSLATION_LOADERS } from '../i18n/ops-i18n.constants';
import { OpsI18nService } from './ops-i18n-service';

describe('OpsI18nService', { timeout: 30_000 }, () => {
  let translate: TranslateService;
  let service: OpsI18nService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
    translate = TestBed.inject(TranslateService);
    service = TestBed.inject(OpsI18nService);
  });

  afterEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it('loads English and activates it when nothing is stored', async () => {
    const setTranslation = vi.spyOn(translate, 'setTranslation');
    await service.start();
    expect(setTranslation).toHaveBeenCalledWith('en', expect.any(Object), true);
    expect(translate.getCurrentLang()).toBe('en');
  });

  it('activates the stored language and loads its bundle', async () => {
    localStorage.setItem(OPS_LANGUAGE_STORAGE_KEY, 'hi');
    const setTranslation = vi.spyOn(translate, 'setTranslation');
    await service.start();
    expect(setTranslation).toHaveBeenCalledWith('hi', expect.any(Object), true);
    expect(translate.getCurrentLang()).toBe('hi');
  });

  it('falls back to English for an unsupported stored language', async () => {
    localStorage.setItem(OPS_LANGUAGE_STORAGE_KEY, 'xx');
    await service.start();
    expect(translate.getCurrentLang()).toBe('en');
  });

  it('respects a language the host already chose and does not reload bundles twice', async () => {
    translate.use('ta');
    const setTranslation = vi.spyOn(translate, 'setTranslation');
    await service.start();
    await service.start();
    const langs = setTranslation.mock.calls.map((c) => c[0]);
    expect(langs.sort()).toEqual(['en', 'ta']);
  });

  it('loads a bundle when the language changes later', async () => {
    await service.start();
    const setTranslation = vi.spyOn(translate, 'setTranslation');
    translate.use('te');
    await vi.waitFor(() => expect(setTranslation).toHaveBeenCalledWith('te', expect.any(Object), true));
  });

  it('keeps going and warns when a bundle cannot be loaded', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});
    const original = OPS_TRANSLATION_LOADERS.en;
    OPS_TRANSLATION_LOADERS.en = () => Promise.reject(new Error('offline'));
    try {
      await service.start();
    } finally {
      OPS_TRANSLATION_LOADERS.en = original;
    }
    expect(warn).toHaveBeenCalled();
    expect(translate.getCurrentLang()).toBe('en');
  });

  it('survives unreadable storage', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    await service.start();
    expect(translate.getCurrentLang()).toBe('en');
  });

  it('stops listening on destroy', async () => {
    await service.start();
    service.ngOnDestroy();
    const setTranslation = vi.spyOn(translate, 'setTranslation');
    translate.use('kn');
    await Promise.resolve();
    expect(setTranslation).not.toHaveBeenCalledWith('kn', expect.anything(), true);
  });
});
