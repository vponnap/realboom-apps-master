import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { ReportsI18nService } from './reports-i18n.service';
import { REPORTS_SUPPORTED_LANGUAGES, REPORTS_TRANSLATION_LOADERS } from './reports-remote.constants';

describe('ReportsI18nService', { timeout: 30_000 }, () => {
  let service: ReportsI18nService;
  let translate: TranslateService;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
    translate = TestBed.inject(TranslateService);
    service = TestBed.inject(ReportsI18nService);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
  });

  it('loads the English fallback and the current language, merging into what the host already has', async () => {
    translate.setTranslation('en', { host: { key: 'host text' } });
    translate.use('en');
    await service.start();
    expect(translate.instant('host.key')).toBe('host text');
    expect(translate.instant('reports.dashboard.cards.totalReports')).not.toBe('reports.dashboard.cards.totalReports');
  });

  it('loads the bundle of the language the host switches to, once', async () => {
    const spy = vi.spyOn(REPORTS_TRANSLATION_LOADERS, 'hi');
    translate.use('en');
    await service.start();
    translate.use('hi');
    await vi.waitFor(() => expect(translate.instant('reports.dashboard.cards.totalReports')).not.toBe('reports.dashboard.cards.totalReports'));
    expect(spy).toHaveBeenCalledTimes(1);
    translate.use('en');
    translate.use('hi');
    await service.start();
    expect(spy).toHaveBeenCalledTimes(1);
  });

  it('falls back to English for a language the portal does not ship', async () => {
    const english = vi.spyOn(REPORTS_TRANSLATION_LOADERS, 'en');
    translate.setTranslation('xx', {});
    translate.use('xx');
    await service.start();
    expect(english).toHaveBeenCalledTimes(1);
  });

  it('ships a bundle for every supported language', async () => {
    for (const lang of REPORTS_SUPPORTED_LANGUAGES) {
      const bundle = await REPORTS_TRANSLATION_LOADERS[lang]();
      expect(Object.keys(bundle.default).length).toBeGreaterThan(0);
    }
  });

  it('warns and keeps going when a bundle cannot be loaded', async () => {
    vi.spyOn(REPORTS_TRANSLATION_LOADERS, 'en').mockRejectedValue(new Error('offline'));
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    await service.start();
    expect(warn).toHaveBeenCalled();
  });

  it('stops listening for language changes when destroyed', async () => {
    await service.start();
    const spy = vi.spyOn(REPORTS_TRANSLATION_LOADERS, 'ta');
    service.ngOnDestroy();
    translate.use('ta');
    await Promise.resolve();
    expect(spy).not.toHaveBeenCalled();
  });
});
