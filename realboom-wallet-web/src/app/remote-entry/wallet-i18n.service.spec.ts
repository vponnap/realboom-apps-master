import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { Subject } from 'rxjs';
import { vi } from 'vitest';
import { WALLET_SUPPORTED_LANGUAGES, WALLET_TRANSLATION_LOADERS } from './wallet-remote.constants';
import { WalletI18nService } from './wallet-i18n.service';

describe('WalletI18nService', { timeout: 30_000 }, () => {
  let langChange: Subject<{ lang: string }>;
  let current: string | undefined;
  let translate: { onLangChange: Subject<{ lang: string }>; getCurrentLang: () => string | undefined; setTranslation: ReturnType<typeof vi.fn> };
  let service: WalletI18nService;

  beforeEach(() => {
    langChange = new Subject();
    current = 'en';
    translate = { onLangChange: langChange, getCurrentLang: () => current, setTranslation: vi.fn() };
    TestBed.configureTestingModule({ providers: [{ provide: TranslateService, useValue: translate }] });
    service = TestBed.inject(WalletI18nService);
  });
  afterEach(() => {
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
  });

  it('loads English once, even when it is also the current language', async () => {
    await service.start();
    await service.start();
    expect(translate.setTranslation).toHaveBeenCalledTimes(1);
    expect(translate.setTranslation).toHaveBeenCalledWith('en', expect.any(Object), true);
  });

  it('also loads the current language, and one the host switches to later', async () => {
    current = 'hi';
    await service.start();
    expect(translate.setTranslation.mock.calls.map((c) => c[0]).sort()).toEqual(['en', 'hi']);
    langChange.next({ lang: 'ta' });
    await vi.waitFor(() => expect(translate.setTranslation).toHaveBeenCalledWith('ta', expect.any(Object), true));
  });

  it('falls back to English for an unsupported language', async () => {
    current = 'xx';
    await service.start();
    expect(translate.setTranslation).toHaveBeenCalledTimes(1);
    expect(translate.setTranslation.mock.calls[0][0]).toBe('en');
  });

  it('keeps going and warns when a bundle cannot be loaded', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    vi.spyOn(WALLET_TRANSLATION_LOADERS, 'en').mockRejectedValue(new Error('404'));
    await service.start();
    expect(translate.setTranslation).not.toHaveBeenCalled();
    expect(warn).toHaveBeenCalled();
  });

  it('stops listening for language changes on destroy', async () => {
    await service.start();
    service.ngOnDestroy();
    langChange.next({ lang: 'kn' });
    await Promise.resolve();
    expect(translate.setTranslation).toHaveBeenCalledTimes(1);
  });

  it('ships a bundle loader for every supported language', () => {
    expect(Object.keys(WALLET_TRANSLATION_LOADERS).sort()).toEqual([...WALLET_SUPPORTED_LANGUAGES].sort());
  });

  it.each([...WALLET_SUPPORTED_LANGUAGES])('the %s bundle loads and has the wallet namespaces', async (lang) => {
    const bundle = (await WALLET_TRANSLATION_LOADERS[lang]()).default;
    expect(Object.keys(bundle)).toEqual(expect.arrayContaining(['adminWallet', 'agentWallet']));
  }, 30_000);
});
