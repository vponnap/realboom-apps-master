import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../environments/environment';
import { ACCESS_TOKEN_STORAGE_KEY } from '../core/constants/auth.constants';
import { AGENT_WALLET_API, IDEMPOTENCY_KEY_HEADER } from './agent-wallet.constants';
import { AgentLoadRequest, AgentSummary, JournalView } from './agent-wallet.models';
import { AgentWalletService, WalletEmptyResponseError } from './agent-wallet.service';

const BASE = environment.walletApiUrl;

const SUMMARY: AgentSummary = {
  userId: 'agent-1',
  floatAccountId: 'fa-1',
  floatBalance: { code: 'INR', value: 10000.1 },
  creditLimit: { code: 'INR', value: 5000 },
  available: { code: 'INR', value: 15000.1 },
  earningsAccountId: 'ea-1',
  earningsBalance: { code: 'INR', value: 0.3 },
  status: 'ACTIVE',
  floatPerApp: [],
  earningsPerApp: [],
};

/** A JWT whose payload is {@code claims} (unsigned: the service only reads the payload). */
function fakeJwt(claims: object): string {
  const payload = btoa(JSON.stringify(claims)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `header.${payload}.signature`;
}

describe('AgentWalletService', () => {
  let service: AgentWalletService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AgentWalletService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.removeItem(ACCESS_TOKEN_STORAGE_KEY);
  });

  it('reads the summary from the gateway wallet base and unwraps the envelope', () => {
    let result: AgentSummary | undefined;
    service.summary().subscribe((s) => (result = s));

    const req = http.expectOne(`${BASE}${AGENT_WALLET_API.summary}`);
    expect(req.request.method).toBe('GET');
    expect(req.request.url).toBe(`${environment.walletApiUrl}/agent/me`);
    req.flush({ success: true, responseObject: SUMMARY });

    expect(result).toEqual(SUMMARY);
  });

  it('fails the summary with WalletEmptyResponseError (carrying the errorCode) when responseObject is missing', () => {
    let error: unknown;
    service.summary().subscribe({ error: (e: unknown) => (error = e) });

    http.expectOne(`${BASE}${AGENT_WALLET_API.summary}`).flush({ success: false, responseObject: null, errorCode: 'FORBIDDEN' });

    expect(error).toBeInstanceOf(WalletEmptyResponseError);
    expect((error as WalletEmptyResponseError).errorCode).toBe('FORBIDDEN');
  });

  it('sends paging, account and only the non-empty ledger filters, with day bounds in UTC', () => {
    service
      .transactions({ account: 'EARNINGS', app: 'MATRIMONY', direction: 'CREDIT', from: '2026-01-01', to: '2026-01-31' }, 2, 50)
      .subscribe();

    const req = http.expectOne((r) => r.url === `${BASE}${AGENT_WALLET_API.transactions}`);
    expect(req.request.method).toBe('GET');
    const p = req.request.params;
    expect(p.get('page')).toBe('2');
    expect(p.get('size')).toBe('50');
    expect(p.get('account')).toBe('EARNINGS');
    expect(p.get('app')).toBe('MATRIMONY');
    expect(p.get('direction')).toBe('CREDIT');
    expect(p.get('from')).toBe('2026-01-01T00:00:00Z');
    expect(p.get('to')).toBe('2026-01-31T23:59:59Z');
    req.flush({ success: true, responseObject: { content: [], page: 2, size: 50, totalElements: 0, totalPages: 0 } });
  });

  it('leaves empty ledger filters out of the query', () => {
    service.transactions({ account: 'FLOAT', app: '', direction: '', from: '', to: '' }, 0, 20).subscribe();

    const req = http.expectOne((r) => r.url === `${BASE}${AGENT_WALLET_API.transactions}`);
    expect(req.request.params.keys().sort()).toEqual(['account', 'page', 'size']);
    req.flush({ success: true, responseObject: null });
  });

  it('returns an empty page when a list answers without responseObject', () => {
    let page: unknown;
    service.transactions({ account: 'FLOAT', app: '', direction: '', from: '', to: '' }, 3, 10).subscribe((p) => (page = p));

    http.expectOne((r) => r.url === `${BASE}${AGENT_WALLET_API.transactions}`).flush({ success: true, responseObject: null });

    expect(page).toEqual({ content: [], page: 3, size: 10, totalElements: 0, totalPages: 0 });
  });

  it('reads one page of linked customers and unwraps it', () => {
    const body = {
      content: [
        {
          customerUserId: 'c-1',
          linkId: 'l-1',
          appCode: 'MATRIMONY',
          source: 'AGENT_LOAD',
          linkedAt: '2026-01-01T00:00:00Z',
          totalLoadedByAgent: { code: 'INR', value: 100 },
          totalConsumed: { code: 'INR', value: 0 },
          commissionGenerated: { code: 'INR', value: 0 },
          currentBalance: { code: 'INR', value: 100 },
        },
      ],
      page: 1,
      size: 20,
      totalElements: 21,
      totalPages: 2,
    };
    let result: unknown;
    service.customers(1, 20).subscribe((r) => (result = r));

    const req = http.expectOne((r) => r.url === `${BASE}${AGENT_WALLET_API.customers}`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('20');
    req.flush({ success: true, responseObject: body });

    expect(result).toEqual(body);
  });

  it('sends the earnings filters that are set and skips the empty ones', () => {
    service.earnings({ app: '', from: '2026-02-01', to: '' }, 0, 10).subscribe();

    const req = http.expectOne((r) => r.url === `${BASE}${AGENT_WALLET_API.earnings}`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('from')).toBe('2026-02-01T00:00:00Z');
    expect(req.request.params.has('app')).toBe(false);
    expect(req.request.params.has('to')).toBe(false);
    expect(req.request.params.has('account')).toBe(false);
    req.flush({ success: true, responseObject: { content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 } });
  });

  it('looks customers up by the trimmed query and returns [] when responseObject is null', () => {
    let result: unknown;
    service.lookupCustomers('  98765 ').subscribe((r) => (result = r));

    const req = http.expectOne((r) => r.url === `${BASE}${AGENT_WALLET_API.customerLookup}`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('q')).toBe('98765');
    req.flush({ success: true, responseObject: null });

    expect(result).toEqual([]);
  });

  it('posts a load with the Idempotency-Key header equal to the given key and unwraps the journal', () => {
    const request: AgentLoadRequest = { customerUserId: 'c-1', amount: { code: 'INR', value: 500 }, appCode: 'MATRIMONY', note: 'cash', fundingSource: 'CASH_FROM_CUSTOMER' };
    const journal = { journalId: 'j-1', totalAmount: { code: 'INR', value: 500 }, appCode: 'MATRIMONY' } as JournalView;
    let result: JournalView | undefined;
    service.load(request, 'key-123').subscribe((j) => (result = j));

    const req = http.expectOne(`${BASE}${AGENT_WALLET_API.loads}`);
    expect(req.request.method).toBe('POST');
    expect(req.request.url).toBe(`${environment.walletApiUrl}/agent/loads`);
    expect(req.request.headers.has(IDEMPOTENCY_KEY_HEADER)).toBe(true);
    expect(req.request.headers.get('Idempotency-Key')).toBe('key-123');
    expect(req.request.body).toEqual(request);
    req.flush({ success: true, responseObject: journal });

    expect(result).toEqual(journal);
  });

  it('fails the load with WalletEmptyResponseError when the journal is missing', () => {
    let error: unknown;
    service.load({ customerUserId: 'c-1', amount: { code: 'INR', value: 1 }, appCode: 'MATRIMONY', fundingSource: 'AGENT_FLOAT' }, 'k').subscribe({ error: (e: unknown) => (error = e) });

    http.expectOne(`${BASE}${AGENT_WALLET_API.loads}`).flush({ success: true, responseObject: null });

    expect(error).toBeInstanceOf(WalletEmptyResponseError);
    expect((error as WalletEmptyResponseError).message).toBe('EMPTY_RESPONSE');
  });

  it('reads the granted apps from the apps claim of the stored access token', () => {
    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, fakeJwt({ sub: 'agent-1', apps: ['MATRIMONY', '', 7, 'RIDE'] }));

    expect(service.grantedApps()).toEqual(['MATRIMONY', 'RIDE']);
  });

  it('returns no granted apps without a token, without the claim, or with a corrupt token', () => {
    expect(service.grantedApps()).toEqual([]);

    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, fakeJwt({ sub: 'agent-1' }));
    expect(service.grantedApps()).toEqual([]);

    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, 'not-a-jwt.%%%.x');
    expect(service.grantedApps()).toEqual([]);
  });

  it('lists only the registered apps the agent is granted for app pickers and filters', () => {
    let codes: string[] | undefined;
    service.onboardedAppCodes().subscribe((c) => (codes = c));

    const req = http.expectOne(`${BASE}${AGENT_WALLET_API.apps}`);
    expect(req.request.method).toBe('GET');
    req.flush({
      success: true,
      responseObject: [
        { appCode: 'MATRIMONY', displayName: 'Matrimony', granted: true },
        { appCode: 'FOOD', displayName: 'Food', granted: false },
        { appCode: 'SHOP', displayName: 'Shop', granted: true },
      ],
    });

    expect(codes).toEqual(['MATRIMONY', 'SHOP']);
  });

  it('lists no app (never the token claim) when the app registry cannot be read', () => {
    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, fakeJwt({ sub: 'agent-1', apps: ['MATRIMONY'] }));
    let codes: string[] | undefined;
    service.onboardedAppCodes().subscribe((c) => (codes = c));

    http.expectOne(`${BASE}${AGENT_WALLET_API.apps}`).flush({}, { status: 503, statusText: 'Unavailable' });

    expect(codes).toEqual([]);
  });
});
