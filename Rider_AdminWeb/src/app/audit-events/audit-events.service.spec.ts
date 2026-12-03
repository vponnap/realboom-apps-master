import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from '../../environments/environment';
import { AuditApiError, AuditEventsService } from './audit-events.service';
import { AUDIT_EMPTY_FILTER } from './audit-events.constants';
import { auditCellRaw, auditPrettyBody, auditSortByTime } from './audit-events.format';
import { AUDIT_TAB_COLUMNS } from './audit-events.constants';
import { AuditEvent } from './audit-events.models';

describe('AuditEventsService', () => {
  let service: AuditEventsService;
  let http: HttpTestingController;
  const base = `${environment.gatewayUrl}/v1/audit/events`;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AuditEventsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('defaults the filter to the last 24 hours', () => {
    const now = new Date(2026, 9, 6, 10, 30);
    const f = service.defaultFilter(now);
    expect(f.from).toBe('2026-10-05T10:30');
    expect(f.to).toBe('');
    expect(f.userId).toBe('');
  });

  it('builds params: omits empty values, trims, converts dates to ISO instants', () => {
    const params = service.buildParams(
      { ...AUDIT_EMPTY_FILTER, userId: ' u-1 ', role: 'AUDITOR', path: '', from: '2026-10-05T10:30', to: '2026-10-06T10:30' },
      'ACCESS',
      2,
      50,
    );
    expect(params.get('userId')).toBe('u-1');
    expect(params.get('role')).toBe('AUDITOR');
    expect(params.has('path')).toBe(false);
    expect(params.get('eventType')).toBe('ACCESS');
    expect(params.get('from')).toBe(new Date('2026-10-05T10:30').toISOString());
    expect(params.get('to')).toBe(new Date('2026-10-06T10:30').toISOString());
    expect(params.get('page')).toBe('2');
    expect(params.get('size')).toBe('50');
  });

  it('clamps size to the server cap of 200 and omits paging for exports', () => {
    expect(service.buildParams(AUDIT_EMPTY_FILTER, null, 0, 1000).get('size')).toBe('200');
    expect(service.buildParams(AUDIT_EMPTY_FILTER, null, -3, 0).get('page')).toBe('0');
    const exportParams = service.buildParams(AUDIT_EMPTY_FILTER, 'COMMUNICATION');
    expect(exportParams.has('page')).toBe(false);
    expect(exportParams.has('size')).toBe(false);
  });

  it('ignores invalid dates', () => {
    expect(service.toInstant('not-a-date')).toBeNull();
    expect(service.toInstant('')).toBeNull();
  });

  it('search unwraps the envelope and fills page defaults', () => {
    let page: unknown;
    service.search(AUDIT_EMPTY_FILTER, 'SCREEN_VIEW', 0, 50).subscribe((p) => (page = p));
    const req = http.expectOne((r) => r.url === base);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('eventType')).toBe('SCREEN_VIEW');
    req.flush({ success: true, responseObject: { content: [{ id: 1, eventType: 'SCREEN_VIEW', occurredAt: '2026-10-06T00:00:00Z' }], totalElements: 1 } });
    expect(page).toMatchObject({ totalElements: 1, number: 0, empty: false });
    expect((page as { content: unknown[] }).content.length).toBe(1);
  });

  it('turns success=false into an AuditApiError', () => {
    let error: unknown;
    service.search(AUDIT_EMPTY_FILTER, null, 0, 50).subscribe({ error: (e) => (error = e) });
    http.expectOne((r) => r.url === base).flush({ success: false, message: 'nope', errorCode: 'X' });
    expect(error).toBeInstanceOf(AuditApiError);
    expect((error as AuditApiError).errorCode).toBe('X');
  });

  it('reads payload, correlation chain and facets from their own paths', () => {
    service.getPayload(7).subscribe();
    http.expectOne(`${base}/7/payload`).flush({ success: true, responseObject: { requestBodyTruncated: false, responseBodyTruncated: true } });

    let chain: unknown[] = [];
    service.getByCorrelation('a/b').subscribe((c) => (chain = c));
    http.expectOne(`${base}/correlation/a%2Fb`).flush({ success: true, responseObject: null });
    expect(chain).toEqual([]);

    let facets: unknown;
    service.getFacets().subscribe((f) => (facets = f));
    http.expectOne(`${base}/facets`).flush({ success: true, responseObject: { roles: ['AUDITOR'] } });
    expect(facets).toEqual({ eventTypes: [], roles: ['AUDITOR'], features: [], screenKeys: [], outcomes: [], channels: [] });
  });

  it('uses the separately privileged path for payload exports', () => {
    service.exportCsv(AUDIT_EMPTY_FILTER, null, true).subscribe();
    http.expectOne((r) => r.url === `${base}/export/payloads`).flush(new Blob(['a']));
    service.exportCsv(AUDIT_EMPTY_FILTER, null, false).subscribe();
    http.expectOne((r) => r.url === `${base}/export`).flush(new Blob(['a']));
  });

  it('classifies 401/403 as forbidden and anything else as failed', () => {
    expect(service.classifyError(new HttpErrorResponse({ status: 403 }))).toBe('forbidden');
    expect(service.classifyError(new HttpErrorResponse({ status: 500 }))).toBe('failed');
    expect(service.classifyError(new Error('x'))).toBe('failed');
  });
});

describe('audit format helpers', () => {
  const ev: AuditEvent = {
    id: 1,
    eventType: 'COMMUNICATION',
    occurredAt: '2026-10-06T10:00:00Z',
    feature: null,
    module: 'NOTIFY',
    privilegeIds: [660, 661],
    details: { templateCode: 'OTP_SMS', attempt: '2' },
  };

  it('reads the first non-empty key from event or details', () => {
    // a field on the event itself
    const type = AUDIT_TAB_COLUMNS.ALL.find((c) => c.id === 'eventType')!;
    expect(auditCellRaw(ev, type)).toBe('COMMUNICATION');
    // the first non-empty key of the details object (templateCode is tried before eventCode and template)
    const template = AUDIT_TAB_COLUMNS.COMMUNICATION.find((c) => c.id === 'template')!;
    expect(auditCellRaw(ev, template)).toBe('OTP_SMS');
    // a details value that is not text is shown as text
    const attempt = AUDIT_TAB_COLUMNS.COMMUNICATION.find((c) => c.id === 'attempt')!;
    expect(auditCellRaw(ev, attempt)).toBe('2');
    // none of the keys present: empty
    const gateway = AUDIT_TAB_COLUMNS.PAYMENT_GATEWAY.find((c) => c.id === 'gateway')!;
    expect(auditCellRaw(ev, gateway)).toBe('');
  });

  it('pretty-prints JSON and leaves other text alone', () => {
    expect(auditPrettyBody('{"a":1}')).toBe('{\n  "a": 1\n}');
    expect(auditPrettyBody('{"a":1')).toBe('{"a":1');
    expect(auditPrettyBody(null)).toBe('');
  });

  it('sorts by time without mutating the input', () => {
    const rows = [{ occurredAt: '2026-10-06T10:00:00Z' }, { occurredAt: '2026-10-06T09:00:00Z' }];
    expect(auditSortByTime(rows, 'asc')[0].occurredAt).toBe('2026-10-06T09:00:00Z');
    expect(rows[0].occurredAt).toBe('2026-10-06T10:00:00Z');
  });
});
