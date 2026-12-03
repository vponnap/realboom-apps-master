import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { Subject } from 'rxjs';
import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { vi } from 'vitest';
import { RemoteTranslationsService } from './remote-translations-service';

/**
 * The service builds its file url with `new URL('./assets/i18n/<lang>.json', import.meta.url)`, which the test
 * bundler rewrites, so the requests are told apart by the order they are made in (and by what gets merged).
 */
describe('RemoteTranslationsService', () => {
  let http: HttpTestingController;
  let setTranslation: ReturnType<typeof vi.fn>;
  let langChange: Subject<{ lang: string }>;
  let current: string | undefined;

  function create(): RemoteTranslationsService {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: TranslateService, useValue: { getCurrentLang: () => current, setTranslation, onLangChange: langChange } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    return TestBed.inject(RemoteTranslationsService);
  }

  function requests(): TestRequest[] {
    return http.match(() => true);
  }

  beforeEach(() => {
    setTranslation = vi.fn();
    langChange = new Subject();
    current = undefined;
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
  });
  afterEach(() => vi.restoreAllMocks());

  it('merges the English fallback first and the active language too', () => {
    current = 'ta';
    create().start();
    const [en, ta, ...rest] = requests();
    expect(rest).toEqual([]);
    expect(en.request.method).toBe('GET');
    en.flush({ a: 'A' });
    ta.flush({ a: 'B' });
    expect(setTranslation).toHaveBeenNthCalledWith(1, 'en', { a: 'A' }, true);
    expect(setTranslation).toHaveBeenNthCalledWith(2, 'ta', { a: 'B' }, true);
  });

  it('loads only English when no language is active yet, and each language once', () => {
    const s = create();
    s.start();
    s.start();
    const first = requests();
    expect(first).toHaveLength(1);
    first[0].flush({});
    langChange.next({ lang: 'en' });
    expect(requests()).toHaveLength(0);
    langChange.next({ lang: 'hi' });
    const hi = requests();
    expect(hi).toHaveLength(1);
    hi[0].flush({ k: 'v' });
    expect(setTranslation).toHaveBeenLastCalledWith('hi', { k: 'v' }, true);
    langChange.next({ lang: 'hi' });
    expect(requests()).toHaveLength(0);
  });

  it('warns and lets the language be tried again after a failed load', () => {
    const s = create();
    s.start();
    requests()[0].flush('x', { status: 404, statusText: 'Not Found' });
    expect(console.warn).toHaveBeenCalled();
    expect(setTranslation).not.toHaveBeenCalled();
    langChange.next({ lang: 'en' });
    const retry = requests();
    expect(retry).toHaveLength(1);
    retry[0].flush({});
    expect(setTranslation).toHaveBeenCalledTimes(1);
  });
});
