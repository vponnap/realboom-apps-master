import { TestBed } from '@angular/core/testing';
import { Observable, Subject, of, throwError } from 'rxjs';
import { ROU_REFERENCE_FETCHER, RouReferenceFetcher, RouReferenceList, RouReferencePage } from './rou-reference-options.model';
import { RouReferenceOptionsService, rouReferenceValues } from './rou-reference-options.service';

describe('RouReferenceOptionsService', () => {
  let fetcher: ReturnType<typeof vi.fn<RouReferenceFetcher>>;

  function service(): RouReferenceOptionsService {
    TestBed.configureTestingModule({ providers: [{ provide: ROU_REFERENCE_FETCHER, useValue: fetcher }] });
    return TestBed.inject(RouReferenceOptionsService);
  }

  const page = (...values: string[]): RouReferencePage => ({ content: values.map((value) => ({ value })) });

  beforeEach(() => {
    fetcher = vi.fn<RouReferenceFetcher>().mockReturnValue(of(page('Hindu', 'Muslim')));
  });

  it('maps a page to its active, trimmed, distinct values in order', () => {
    expect(
      rouReferenceValues({
        content: [{ value: ' Hindu ' }, { value: 'hindu' }, { value: 'Off', active: false }, { value: '' }, { value: 'Sikh', active: true }],
      }),
    ).toEqual(['Hindu', 'Sikh']);
    expect(rouReferenceValues(null)).toEqual([]);
    expect(rouReferenceValues({ content: undefined as never })).toEqual([]);
  });

  it('reads a list once, shows it loaded, and keeps it for the session', () => {
    const s = service();
    const seen: RouReferenceList[] = [];
    s.list$('RELIGION').subscribe((list) => seen.push(list));
    s.list$('RELIGION').subscribe();

    expect(fetcher).toHaveBeenCalledTimes(1);
    expect(fetcher).toHaveBeenCalledWith('RELIGION', null);
    expect(seen.at(-1)).toEqual({ status: 'loaded', values: ['Hindu', 'Muslim'] });
    expect(s.snapshot('RELIGION').values).toEqual(['Hindu', 'Muslim']);
    expect(s.list$('RELIGION')).toBe(s.list$('RELIGION'));
  });

  it('is loading while the read is in flight', () => {
    const pending = new Subject<RouReferencePage>();
    fetcher.mockReturnValue(pending as Observable<RouReferencePage>);
    const s = service();

    expect(s.snapshot('COUNTRY')).toEqual({ status: 'loading', values: [] });
    pending.next(page('India'));
    expect(s.snapshot('COUNTRY')).toEqual({ status: 'loaded', values: ['India'] });
  });

  it('keeps a list per parent: the states of one country are not the states of another', () => {
    fetcher.mockImplementation((_category, parent) => of(page(parent === 'India' ? 'Goa' : 'Bagmati')));
    const s = service();

    expect(s.snapshot('STATE', 'India').values).toEqual(['Goa']);
    expect(s.snapshot('STATE', 'Nepal').values).toEqual(['Bagmati']);
    expect(s.snapshot('STATE', ' india ').values).toEqual(['Goa']);
    expect(fetcher).toHaveBeenCalledTimes(2);
    expect(fetcher).toHaveBeenCalledWith('STATE', 'India');
  });

  it('a failed read is reported as failed, is not kept, and retry asks again', () => {
    fetcher.mockReturnValueOnce(throwError(() => new Error('401')));
    const s = service();

    expect(s.snapshot('EDUCATION')).toEqual({ status: 'failed', values: [] });
    s.retry('EDUCATION');
    expect(s.snapshot('EDUCATION')).toEqual({ status: 'loaded', values: ['Hindu', 'Muslim'] });
    expect(fetcher).toHaveBeenCalledTimes(2);

    s.retry('EDUCATION');
    expect(fetcher).toHaveBeenCalledTimes(2);
  });

  it('exposes the empty list a control shows while its parent is not chosen', () => {
    expect(service().empty).toEqual({ status: 'loaded', values: [] });
  });
});
