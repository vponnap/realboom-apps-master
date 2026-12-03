import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { WALLET_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { WalletAdminService } from './wallet-admin.service';
import { IdempotencyKeyHolder } from './wallet-idempotency';
import { IDEMPOTENCY_HEADER } from './wallet.constants';

const OK = { success: true, responseObject: {} };

describe('WalletAdminService', () => {
  let service: WalletAdminService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(WalletAdminService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('builds every admin URL under the wallet admin base', () => {
    expect(WALLET_ADMIN_URL.endsWith('/api/v1/wallet/admin')).toBe(true);
  });

  it('sends the Idempotency-Key on a grant (plain body, no requestObject wrapper)', () => {
    const body = { userId: 'u1', amount: { code: 'INR', value: 10 }, appCode: 'MATRIMONY', reason: 'promo' };
    service.grant(body, 'key-1').subscribe();
    const req = http.expectOne(`${WALLET_ADMIN_URL}/grants`);
    expect(req.request.method).toBe('POST');
    expect(req.request.headers.get(IDEMPOTENCY_HEADER)).toBe('key-1');
    expect(req.request.body).toEqual(body);
    req.flush(OK);
  });

  it('sends the Idempotency-Key on a float top-up, an adjustment and a reversal', () => {
    service.floatTopup('a/1', { amount: { code: 'INR', value: 5 }, appCode: 'BESTRIDE', reason: 'paid' }, 'key-2').subscribe();
    const topup = http.expectOne(`${WALLET_ADMIN_URL}/agents/a%2F1/float-topups`);
    expect(topup.request.method).toBe('POST');
    expect(topup.request.headers.get(IDEMPOTENCY_HEADER)).toBe('key-2');
    topup.flush(OK);

    service.adjust({ accountId: 'acc1', direction: 'DEBIT', amount: { code: 'INR', value: 1 }, appCode: 'MATRIMONY', reason: 'fix' }, 'key-3').subscribe();
    const adjust = http.expectOne(`${WALLET_ADMIN_URL}/adjustments`);
    expect(adjust.request.method).toBe('POST');
    expect(adjust.request.headers.get(IDEMPOTENCY_HEADER)).toBe('key-3');
    adjust.flush(OK);

    service.reverse('j1', { reason: 'mistake' }, 'key-4').subscribe();
    const reverse = http.expectOne(`${WALLET_ADMIN_URL}/journals/j1/reverse`);
    expect(reverse.request.method).toBe('POST');
    expect(reverse.request.headers.get(IDEMPOTENCY_HEADER)).toBe('key-4');
    expect(reverse.request.body).toEqual({ reason: 'mistake' });
    reverse.flush(OK);
  });

  it('sends no Idempotency-Key on the non-value PUTs', () => {
    service.setCreditLimit('a1', { creditLimit: { code: 'INR', value: 100 }, reason: 'trusted' }).subscribe();
    const limit = http.expectOne(`${WALLET_ADMIN_URL}/agents/a1/credit-limit`);
    expect(limit.request.method).toBe('PUT');
    expect(limit.request.headers.has(IDEMPOTENCY_HEADER)).toBe(false);
    limit.flush(OK);

    service.setAccountStatus('acc1', { status: 'FROZEN', reason: 'fraud' }).subscribe();
    const status = http.expectOne(`${WALLET_ADMIN_URL}/accounts/acc1/status`);
    expect(status.request.method).toBe('PUT');
    expect(status.request.headers.has(IDEMPOTENCY_HEADER)).toBe(false);
    status.flush(OK);
  });

  it('pages zero-based on the wire, one-based in the UI, and drops blank filters', async () => {
    const result = new Promise((resolve) =>
      service
        .journals(3, 50, { type: 'ADMIN_GRANT', app: '', user: ' u1 ', agent: '', status: '', from: '2026-02-01', to: '2026-02-28' })
        .subscribe(resolve),
    );
    const req = http.expectOne((r) => r.url === `${WALLET_ADMIN_URL}/journals`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('50');
    expect(req.request.params.get('type')).toBe('ADMIN_GRANT');
    expect(req.request.params.get('user')).toBe('u1');
    expect(req.request.params.get('from')).toBe('2026-02-01T00:00:00Z');
    expect(req.request.params.get('to')).toBe('2026-02-28T23:59:59Z');
    expect(req.request.params.has('app')).toBe(false);
    expect(req.request.params.has('agent')).toBe(false);
    expect(req.request.params.has('status')).toBe(false);
    req.flush({ success: true, responseObject: { content: [], page: 2, size: 50, totalElements: 120, totalPages: 3 } });
    expect(await result).toMatchObject({ items: [], total: 120, page: 3, pageSize: 50, totalPages: 3 });
  });

  it('caps the page size at the server maximum', () => {
    service.reconciliationRuns(1, 500).subscribe();
    const req = http.expectOne((r) => r.url === `${WALLET_ADMIN_URL}/reconciliation/runs`);
    expect(req.request.params.get('size')).toBe('100');
    req.flush({ success: true, responseObject: { content: [], page: 0, size: 100, totalElements: 0, totalPages: 0 } });
  });

  it('turns a failed envelope into an error carrying the contract errorCode', async () => {
    const failure = new Promise((resolve) =>
      service.grant({ userId: 'u1', amount: { code: 'INR', value: 1 }, appCode: 'MATRIMONY', reason: 'x' }, 'k').subscribe({ error: resolve }),
    );
    http
      .expectOne(`${WALLET_ADMIN_URL}/grants`)
      .flush({ success: false, message: 'frozen', errorCode: 'ACCOUNT_FROZEN' }, { status: 409, statusText: 'Conflict' });
    expect(await failure).toMatchObject({ errorCode: 'ACCOUNT_FROZEN', status: 409 });
  });
});

describe('IdempotencyKeyHolder', () => {
  it('reuses the key while the same request is retried', () => {
    const holder = new IdempotencyKeyHolder();
    const first = holder.keyFor({ action: 'grant', body: { amount: '10.00' } });
    expect(first.length).toBeGreaterThan(0);
    expect(first.length).toBeLessThanOrEqual(100);
    expect(holder.keyFor({ action: 'grant', body: { amount: '10.00' } })).toBe(first);
  });

  it('starts a new key when the request changes or after a reset', () => {
    const holder = new IdempotencyKeyHolder();
    const first = holder.keyFor({ amount: '10.00' });
    const changed = holder.keyFor({ amount: '11.00' });
    expect(changed).not.toBe(first);
    holder.reset();
    expect(holder.keyFor({ amount: '11.00' })).not.toBe(changed);
  });
});
