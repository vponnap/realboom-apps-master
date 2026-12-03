import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { WalletHttpService, toWalletPageView } from './wallet-http.service';
import { IDEMPOTENCY_HEADER, WALLET_MAX_PAGE_SIZE } from './wallet.constants';

describe('WalletHttpService', () => {
  let service: WalletHttpService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(WalletHttpService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => {
    http.verify();
    TestBed.resetTestingModule();
  });

  const error = (fn: (e: UnwrappedError) => void) => ({ next: () => expect.unreachable(), error: fn });

  it('GETs with cleaned query params and opens the envelope', () => {
    let result: unknown;
    service.get('/x', { a: ' 1 ', b: '', c: null }).subscribe((r) => (result = r));
    const req = http.expectOne((r) => r.url === '/x');
    expect(req.request.params.keys()).toEqual(['a']);
    expect(req.request.params.get('a')).toBe('1');
    req.flush({ success: true, responseObject: { ok: 1 } });
    expect(result).toEqual({ ok: 1 });
  });

  it('GETs a page with a zero-based page and a capped size, then makes it one-based', () => {
    let page: unknown;
    service.getPage('/p', 3, 5000, { q: 'z' }).subscribe((r) => (page = r));
    const req = http.expectOne((r) => r.url === '/p');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe(String(WALLET_MAX_PAGE_SIZE));
    expect(req.request.params.get('q')).toBe('z');
    req.flush({ success: true, responseObject: { content: [1, 2], page: 2, size: 100, totalElements: 202, totalPages: 3 } });
    expect(page).toEqual({ items: [1, 2], total: 202, page: 3, pageSize: 100, totalPages: 3 });
  });

  it('clamps a bad page number to the first page and a tiny size to one', () => {
    service.getPage('/p', 0, 0).subscribe();
    const req = http.expectOne((r) => r.url === '/p');
    expect(req.request.params.get('page')).toBe('0');
    expect(req.request.params.get('size')).toBe('1');
    req.flush({ success: true, responseObject: null });
  });

  it('POSTs a plain body with the idempotency key', () => {
    let result: unknown;
    service.post('/w', { amount: '1.00' }, 'key-1').subscribe((r) => (result = r));
    const req = http.expectOne('/w');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ amount: '1.00' });
    expect(req.request.headers.get(IDEMPOTENCY_HEADER)).toBe('key-1');
    req.flush({ success: true, responseObject: 'done' });
    expect(result).toBe('done');
  });

  it('PUTs without an idempotency header when none is given', () => {
    service.put('/w', { v: 1 }).subscribe();
    const req = http.expectOne('/w');
    expect(req.request.method).toBe('PUT');
    expect(req.request.headers.has(IDEMPOTENCY_HEADER)).toBe(false);
    req.flush({ success: true, responseObject: null });
  });

  it('turns a success:false envelope into an UnwrappedError', () => {
    let failure: UnwrappedError | undefined;
    service.get('/x').subscribe(error((e) => (failure = e)));
    http.expectOne('/x').flush({ success: false, message: 'nope', errorCode: 'ACCOUNT_FROZEN' });
    expect(failure).toMatchObject({ message: 'nope', errorCode: 'ACCOUNT_FROZEN', status: 200 });
  });

  it('turns an HTTP error into an UnwrappedError with the server message and code', () => {
    let failure: UnwrappedError | undefined;
    service.post('/x', {}).subscribe(error((e) => (failure = e)));
    http.expectOne('/x').flush({ message: 'Conflict', errorCode: 'VERSION_CONFLICT' }, { status: 409, statusText: 'Conflict' });
    expect(failure).toMatchObject({ message: 'Conflict', errorCode: 'VERSION_CONFLICT', status: 409 });
  });

  it('turns a network error into an UnwrappedError', () => {
    let failure: UnwrappedError | undefined;
    service.get('/x').subscribe(error((e) => (failure = e)));
    http.expectOne('/x').error(new ProgressEvent('error'), { status: 0, statusText: 'Unknown' });
    expect(failure?.status).toBe(0);
  });

  it('wraps a plain Error and an unknown throw with status 0', () => {
    const wrap = (thrown: unknown) => {
      let failure: UnwrappedError | undefined;
      // Reach the private handler through a request whose body parsing throws.
      (service as unknown as { fail(e: unknown): { subscribe(o: object): void } }).fail(thrown).subscribe(error((e) => (failure = e)));
      return failure;
    };
    expect(wrap(new Error('boom'))).toEqual({ message: 'boom', status: 0 });
    expect(wrap('weird')).toEqual({ message: '', status: 0 });
    const ours: UnwrappedError = { message: 'm', status: 400 };
    expect(wrap(ours)).toBe(ours);
    expect(new HttpErrorResponse({ status: 500 }).status).toBe(500);
  });
});

describe('toWalletPageView', () => {
  it('copes with a missing result', () => {
    expect(toWalletPageView(null, 20)).toEqual({ items: [], total: 0, page: 1, pageSize: 20, totalPages: 1 });
  });
  it('derives totals and pages when the server sends only content', () => {
    expect(toWalletPageView({ content: [1, 2, 3] } as never, 2)).toEqual({ items: [1, 2, 3], total: 3, page: 1, pageSize: 2, totalPages: 2 });
  });
});
