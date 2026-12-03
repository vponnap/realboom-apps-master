import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthService } from '../shared/services/auth-service';
import { UnwrappedError } from '../shared/models/api-envelopes.models';
import { CHANGE_REQUESTS_URL } from '../shared/constants/service-urls.constants';
import { ChangeRequestsService } from './change-requests.service';
import { ChangeRequestView } from './change-requests.models';
import { canDecide, canWithdraw, idsFromToken, isMaker, jsonLines, lineHighlight, parseConfigSubject } from './change-requests.util';

function view(over: Partial<ChangeRequestView> = {}): ChangeRequestView {
  return {
    id: 'r1', subjectType: 'CONFIG_SETTING', subjectId: 'k|GLOBAL|', title: 't', summary: null, status: 'PENDING', maker: 'u-maker',
    makerComment: null, checker: null, checkerComment: null, instanceId: null, flowKey: 'f', previousRequestId: null, beforeHash: 'h',
    createdAt: '2026-01-01T00:00:00Z', decidedAt: null, appliedAt: null, applyAttempts: 0, nextApplyAt: null, applyError: null, ...over,
  };
}

describe('ChangeRequestsService', () => {
  let service: ChangeRequestsService;
  let http: HttpTestingController;
  let user: { id: string } | null;

  beforeEach(() => {
    user = { id: 'u-checker' };
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { get currentUser() { return user; }, canAccess: (p: string) => p === 'review_changes' } },
      ],
    });
    service = TestBed.inject(ChangeRequestsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('builds the list query: zero-based page, `size`, only set filters', async () => {
    const result = new Promise((resolve) => service.list(2, 20, { status: 'PENDING', pendingForMe: true, mine: false, subjectType: ' ' }).subscribe(resolve));
    const req = http.expectOne((r) => r.url === CHANGE_REQUESTS_URL);
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('20');
    expect(req.request.params.get('status')).toBe('PENDING');
    expect(req.request.params.get('pendingForMe')).toBe('true');
    expect(req.request.params.has('mine')).toBe(false);
    expect(req.request.params.has('subjectType')).toBe(false);
    req.flush({ status: true, object: { items: [view()], page: 1, size: 20, total: 41 } }, { headers: { 'X-Total-Count': '41' } });
    expect(await result).toMatchObject({ total: 41, page: 2, items: [{ id: 'r1' }] });
  });

  it('pendingCount reads the total of a size-1 pendingForMe list', async () => {
    const result = new Promise((resolve) => service.pendingCount().subscribe(resolve));
    const req = http.expectOne((r) => r.url === CHANGE_REQUESTS_URL);
    expect(req.request.params.get('size')).toBe('1');
    req.flush({ status: true, object: { items: [], page: 0, size: 1, total: 7 } });
    expect(await result).toBe(7);
  });

  it('approve posts a trimmed optional comment; no body without one', async () => {
    const a = new Promise((resolve) => service.approve('r 1', '  ok  ').subscribe(resolve));
    const r1 = http.expectOne(`${CHANGE_REQUESTS_URL}/r%201/approve`);
    expect(r1.request.body).toEqual({ comment: 'ok' });
    r1.flush({ status: true, object: view({ status: 'APPLIED' }) });
    expect(await a).toMatchObject({ status: 'APPLIED' });

    const b = new Promise((resolve) => service.approve('r1').subscribe(resolve));
    const r2 = http.expectOne(`${CHANGE_REQUESTS_URL}/r1/approve`);
    expect(r2.request.body).toBeNull();
    r2.flush({ status: true, object: view() });
    await b;
  });

  it('reject requires a non-blank comment before any request is sent', async () => {
    const err = await new Promise<UnwrappedError>((resolve) => service.reject('r1', '   ').subscribe({ error: resolve }));
    expect(err.status).toBe(400);
    http.expectNone(`${CHANGE_REQUESTS_URL}/r1/reject`);
  });

  it('reject sends the comment; a 403 (four-eyes) surfaces as status 403', async () => {
    const pending = new Promise<UnwrappedError>((resolve) => service.reject('r1', 'no').subscribe({ error: resolve }));
    const req = http.expectOne(`${CHANGE_REQUESTS_URL}/r1/reject`);
    expect(req.request.body).toEqual({ comment: 'no' });
    req.flush({ status: false, errorMsg: 'Maker cannot review' }, { status: 403, statusText: 'Forbidden' });
    expect(await pending).toMatchObject({ status: 403, message: 'Maker cannot review' });
  });

  it('a 409 on approve surfaces as status 409', async () => {
    const pending = new Promise<UnwrappedError>((resolve) => service.approve('r1').subscribe({ error: resolve }));
    http.expectOne(`${CHANGE_REQUESTS_URL}/r1/approve`).flush({ status: false, errorMsg: 'Not pending' }, { status: 409, statusText: 'Conflict' });
    expect((await pending).status).toBe(409);
  });

  it('timeline treats 404 as an empty timeline but rethrows other errors', async () => {
    const a = new Promise((resolve) => service.timeline('r1').subscribe(resolve));
    http.expectOne(`${CHANGE_REQUESTS_URL}/r1/timeline`).flush({ status: false, errorMsg: 'no instance' }, { status: 404, statusText: 'Not Found' });
    expect(await a).toBeNull();

    const b = new Promise<UnwrappedError>((resolve) => service.timeline('r2').subscribe({ error: resolve }));
    http.expectOne(`${CHANGE_REQUESTS_URL}/r2/timeline`).flush({ status: false }, { status: 500, statusText: 'Server Error' });
    expect((await b).status).toBe(500);
  });

  it('four-eyes: the maker cannot decide, another reviewer with the permission can', () => {
    expect(service.mayDecide(view())).toBe(true);
    user = { id: 'u-maker' };
    expect(service.mayDecide(view())).toBe(false);
    expect(service.mayWithdraw(view())).toBe(true);
    expect(service.mayWithdraw(view({ status: 'APPLIED' }))).toBe(false);
  });
});

describe('change-requests.util', () => {
  it('parses CONFIG_SETTING subject ids', () => {
    expect(parseConfigSubject('CONFIG_SETTING', 'dispatch.batchSize|CITY|BLR')).toEqual({ key: 'dispatch.batchSize', scope: 'CITY', cityCode: 'BLR' });
    expect(parseConfigSubject('CONFIG_SETTING', 'a.b|GLOBAL|')).toEqual({ key: 'a.b', scope: 'GLOBAL', cityCode: null });
    expect(parseConfigSubject('PRICING_CONFIG', 'a|GLOBAL|')).toBeNull();
    expect(parseConfigSubject('CONFIG_SETTING', 'garbage')).toBeNull();
  });

  it('isMaker / canDecide / canWithdraw', () => {
    expect(isMaker(view(), ['x', 'u-maker'])).toBe(true);
    expect(isMaker(view(), [])).toBe(false);
    expect(canDecide(view(), ['u-other'], true)).toBe(true);
    expect(canDecide(view(), ['u-other'], false)).toBe(false);
    expect(canDecide(view({ status: 'APPLIED' }), ['u-other'], true)).toBe(false);
    expect(canWithdraw(view(), ['u-maker'])).toBe(true);
  });

  it('reads ids from a JWT and ignores garbage', () => {
    const payload = btoa(JSON.stringify({ sub: 'abc', role: 'X' })).replace(/=+$/, '');
    expect(idsFromToken(`h.${payload}.s`)).toEqual(['abc']);
    expect(idsFromToken('nonsense')).toEqual([]);
    expect(idsFromToken(null)).toEqual([]);
  });

  it('prints JSON lines with diff paths and highlights by side', () => {
    const lines = jsonLines({ fees: { pct: 5 }, a: [1, 2], 'odd.key': 1 });
    expect(lines.map((l) => l.text)[0]).toBe('{');
    expect(lines.find((l) => l.text.includes('"pct"'))?.path).toBe('fees.pct');
    expect(lines.find((l) => l.text.includes('"odd.key"'))?.path).toBe('["odd.key"]');
    const entries = [
      { path: 'fees.pct', change: 'CHANGED' as const, before: 5, after: 6 },
      { path: 'a[1]', change: 'REMOVED' as const, before: 2, after: undefined },
    ];
    expect(lineHighlight('fees.pct', entries, 'before')).toBe('changed');
    expect(lineHighlight('a[1]', entries, 'before')).toBe('removed');
    expect(lineHighlight('a[1]', entries, 'after')).toBe('');
    expect(lineHighlight('a[0]', entries, 'before')).toBe('');
  });
});
