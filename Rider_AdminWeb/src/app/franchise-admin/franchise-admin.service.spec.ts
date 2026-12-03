const indexed = (rows: unknown[]) => ({ requestType: 'LIST', success: true, errors: [], object: { content: rows.map(payload => ({ payload })), totalElements: rows.length } });
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { FRANCHISE_URL } from './franchise-admin.constants';
import { FranchiseAdminService, FranchiseErrorService, ledgerQuery, ruleQuery } from './franchise-admin.service';
import { FeeScheduleRequest } from './franchise-admin.models';

const ok = <T>(responseObject: T) => ({ success: true, message: 'Success', responseObject });
const PAGE = { items: [], page: 0, size: 20, totalElements: 0 };

describe('FranchiseAdminService', () => {
  let service: FranchiseAdminService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(FranchiseAdminService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('builds the list queries of the rules and drops blank filters', () => {
    expect(ruleQuery({ scopeLevel: '', franchiseId: ' f1 ', cityCode: 'blr', vertical: ' ride ', activeOn: '2026-10-31' }))
      .toEqual({ scopeLevel: undefined, franchiseId: 'f1', cityCode: 'BLR', vertical: 'RIDE', activeOn: '2026-10-31' });
    expect(ruleQuery({})).toEqual({ scopeLevel: undefined, franchiseId: undefined, cityCode: undefined, vertical: undefined, activeOn: undefined });
    expect(ledgerQuery({ franchiseId: ' f ', party: '', partyRef: ' u1 ', eventType: ' PAYMENT ', from: '2026-10-01', to: '2026-10-31' }))
      .toEqual({ franchiseId: 'f', party: undefined, partyRef: 'u1', eventType: 'PAYMENT', from: '2026-10-01', to: '2026-10-31' });
  });

  it('lists each rule kind from zero-based pages with EAV filter groups', () => {
 const calls: [() => void, string][] = [
  [() => service.listFeeSchedules({ scopeLevel: 'VERTICAL', vertical: 'ride' }, 2, 50).subscribe(), 'FRANCHISE_FEE_SCHEDULE'],
  [() => service.listCommissionPlans({ scopeLevel: 'VERTICAL', vertical: 'ride' }, 2, 50).subscribe(), 'FRANCHISE_COMMISSION_PLAN'],
  [() => service.listReferralPlans({ scopeLevel: 'VERTICAL', vertical: 'ride' }, 2, 50).subscribe(), 'FRANCHISE_REFERRAL_PLAN'],
  [() => service.listPayoutRules({ scopeLevel: 'VERTICAL', vertical: 'ride' }, 2, 50).subscribe(), 'FRANCHISE_PAYOUT_RULE'],
 ];
 for (const [call, model] of calls) {
  call(); const req = http.expectOne(request => request.url.endsWith('/search/elastic/' + model + '/getall'));
  expect(req.request.method).toBe('POST');
  expect(req.request.body).toEqual(expect.objectContaining({ requestType: 'LIST', pageNo: 2, pageSize: 50 }));
  expect(req.request.body.searchQuery.group.group).toEqual([
   { field: 'text1', operator: 'EQ', value: 'VERTICAL' }, { field: 'text4', operator: 'EQ', value: 'RIDE' },
  ]); req.flush(indexed([]));
 }
});

  it('reads switched-on event types or the entire indexed catalog', () => {
 let rows: unknown;
 service.listEventTypes().subscribe(value => rows = value);
 const req = http.expectOne(request => request.url.endsWith('/FRANCHISE_EVENT_TYPE/getall'));
 expect(req.request.body.searchQuery.group.group).toContainEqual({ field: 'text4', operator: 'EQ', value: 'true' });
 req.flush(indexed([{ code: 'RIDE_COMPLETED' }])); expect(rows).toEqual([{ code: 'RIDE_COMPLETED' }]);
 service.listEventTypes(false).subscribe();
 const all = http.expectOne(request => request.url.endsWith('/FRANCHISE_EVENT_TYPE/getall'));
 expect(all.request.body.searchQuery).toBeUndefined(); all.flush(indexed([]));
});

  it('applies the default commission plans with the values given', () => {
    let read: unknown;
    service.applyDefaultCommissionPlans({ subscriptionOwnerBp: 4000 }).subscribe((results) => (read = results));
    const req = http.expectOne((r) => r.url === `${FRANCHISE_URL}/commission-plans/defaults`);
    expect(req.request.method).toBe('POST');
    expect(JSON.stringify(req.request.body)).toContain('"subscriptionOwnerBp":4000');
    req.flush(ok([{ outcome: 'CREATED', planId: 'p-1' }]));
    expect(read).toEqual([{ outcome: 'CREATED', planId: 'p-1' }]);

    service.applyDefaultCommissionPlans().subscribe();
    http.expectOne((r) => r.url === `${FRANCHISE_URL}/commission-plans/defaults`).flush(ok([]));
  });

  it('never sends a negative page', () => {
 service.listFeeSchedules({}, -3, 20).subscribe();
 const req = http.expectOne(request => request.url.endsWith('/FRANCHISE_FEE_SCHEDULE/getall'));
 expect(req.request.body.pageNo).toBe(0); req.flush(indexed([]));
});

  it('wraps creates and updates in requestObject and never sends a tenant or person', () => {
    const body: FeeScheduleRequest = {
      scopeLevel: 'PLATFORM', effectiveFrom: '2026-01-01', currency: 'INR', terms: { feeType: 'FIXED', fixedAmount: { code: 'INR', value: 100 }, gstTreatment: 'NOT_APPLICABLE' },
    };
    service.createFeeSchedule(body).subscribe();
    const create = http.expectOne(`${FRANCHISE_URL}/fee-schedules`);
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual({ requestObject: body });
    expect(JSON.stringify(create.request.body)).not.toMatch(/tenant|partyUserId/i);
    create.flush(ok({ id: 'x' }));

    service.updateFeeSchedule('a/b', { ...body, version: 3 }).subscribe();
    const update = http.expectOne(`${FRANCHISE_URL}/fee-schedules/a%2Fb`);
    expect(update.request.method).toBe('PUT');
    expect(update.request.body).toEqual({ requestObject: { ...body, version: 3 } });
    update.flush(ok({ id: 'x' }));
  });

  it('reaches the other write endpoints', () => {
    const calls: [() => void, string, string][] = [
      [() => service.createCommissionPlan({} as never).subscribe(), 'POST', '/commission-plans'],
      [() => service.updateCommissionPlan('p1', {} as never).subscribe(), 'PUT', '/commission-plans/p1'],
      [() => service.createReferralPlan({} as never).subscribe(), 'POST', '/referral-plans'],
      [() => service.updateReferralPlan('r1', {} as never).subscribe(), 'PUT', '/referral-plans/r1'],
      [() => service.createPayoutRule({} as never).subscribe(), 'POST', '/payout-rules'],
      [() => service.updatePayoutRule('u1', {} as never).subscribe(), 'PUT', '/payout-rules/u1'],
      [() => service.decidePayout('d1', { decision: 'APPROVE', note: 'ok' }).subscribe(), 'PUT', '/payouts/d1/decision'],
      [() => service.getCommissionPlan('p 1').subscribe(), 'GET', '/commission-plans/p%201'],
      [() => service.getFeeSchedule('f 1').subscribe(), 'GET', '/fee-schedules/f%201'],
      [() => service.getReferralPlan('r1').subscribe(), 'GET', '/referral-plans/r1'],
      [() => service.getPayoutRule('u1').subscribe(), 'GET', '/payout-rules/u1'],
    ];
    for (const [call, method, path] of calls) {
      call();
      const req = http.expectOne(`${FRANCHISE_URL}${path}`);
      expect(req.request.method).toBe(method);
      req.flush(ok({}));
    }
  });

  it('resolves a rule with the kind and the scope asked for', () => {
    service.resolve({ kind: 'FEE_SCHEDULE', cityCode: 'BLR', date: '2026-10-31' }).subscribe();
    const req = http.expectOne((r) => r.url === `${FRANCHISE_URL}/rules/resolve`);
    expect(req.request.params.get('kind')).toBe('FEE_SCHEDULE');
    expect(req.request.params.get('cityCode')).toBe('BLR');
    expect(req.request.params.get('date')).toBe('2026-10-31');
    expect(req.request.params.has('vertical')).toBe(false);
    req.flush(ok({}));
  });

  it('reads indexed ledger and payout lists and the live statement', () => {
 service.listLedgerEntries({ party: 'OWNER', eventType: 'PAYMENT' }, 1, 20).subscribe();
 const entries = http.expectOne(request => request.url.endsWith('/FRANCHISE_LEDGER_ENTRY/getall'));
 expect(entries.request.body.pageNo).toBe(1);
 expect(entries.request.body.searchQuery.group.group).toContainEqual({ field: 'text2', operator: 'EQ', value: 'OWNER' });
 expect(entries.request.body.searchQuery.group.group).toContainEqual({ field: 'text4', operator: 'EQ', value: 'PAYMENT' });
 entries.flush(indexed([]));
 service.statement({ franchiseId: 'f1', from: '2026-10-01', to: '2026-10-31' }).subscribe();
 const statement = http.expectOne(request => request.url === FRANCHISE_URL + '/ledger/statement');
 expect(statement.request.params.get('franchiseId')).toBe('f1');
 statement.flush(ok({ lines: [], summaries: [] }));
 service.listPayouts({ status: 'REQUESTED', franchiseId: ' f1 ', partyUserId: '' }, 0, 20).subscribe();
 const payouts = http.expectOne(request => request.url.endsWith('/FRANCHISE_PAYOUT/getall'));
 expect(payouts.request.body.searchQuery.group.group).toContainEqual({ field: 'text3', operator: 'EQ', value: 'REQUESTED' });
 expect(payouts.request.body.searchQuery.group.group).toContainEqual({ field: 'text14', operator: 'EQ', value: 'f1' });
 payouts.flush(indexed([]));
});

  it('raises the server text of a failed answer', async () => {
    const failed = new Promise((resolve) => service.createFeeSchedule({} as never).subscribe({ error: resolve }));
    http.expectOne(`${FRANCHISE_URL}/fee-schedules`).flush(
      { success: false, message: 'Another rule of the same scope is already in force', errorCode: 'CONFLICT' }, { status: 409, statusText: 'Conflict' });
    expect(await failed).toMatchObject({ status: 409, errorCode: 'CONFLICT', message: 'Another rule of the same scope is already in force' });
  });
});

describe('FranchiseErrorService', () => {
  let errors: FranchiseErrorService;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()], providers: [provideHttpClient(), provideHttpClientTesting()] });
    TestBed.inject(TranslateService).setTranslation('en', {
      adminFranchise: { errors: { forbidden: 'FORBIDDEN-TEXT', validation: 'VALIDATION-TEXT', unavailable: 'UNAVAILABLE-TEXT', conflict: 'CONFLICT-TEXT', notFound: 'NOT-FOUND-TEXT' } },
      adminShared: { errors: { unknown: 'UNKNOWN-TEXT', server: 'SERVER-TEXT' } },
    });
    TestBed.inject(TranslateService).use('en');
    errors = TestBed.inject(FranchiseErrorService);
  });

  it('shows the server text of a rule or conflict error as it was sent', () => {
    expect(errors.messageFor({ status: 409, message: 'The payout request was already approved', errorCode: 'CONFLICT' }, 'x')).toBe('The payout request was already approved');
    expect(errors.messageFor({ status: 400, message: 'The smallest payout is 100 INR', errorCode: 'INVALID' }, 'x')).toBe('The smallest payout is 100 INR');
  });

  it('maps the 403 of deciding one\'s own payout and the gateway 403 to the translated text', () => {
    expect(errors.messageFor({ status: 403, message: 'You cannot decide your own payout request', errorCode: 'FORBIDDEN' }, 'x')).toBe('FORBIDDEN-TEXT');
    expect(errors.messageFor({ status: 403, message: '' }, 'x')).toBe('FORBIDDEN-TEXT');
  });

  it('lists the failed fields of a validation error after the translated text', () => {
    const err = { status: 400, message: 'Validation failed', errorCode: 'VALIDATION_ERROR', fieldErrors: [{ field: 'terms.feeType', message: 'must be FIXED or PERCENTAGE' }] };
    expect(errors.messageFor(err, 'x')).toBe('VALIDATION-TEXT terms.feeType: must be FIXED or PERCENTAGE');
    expect(errors.messageFor({ status: 400, message: '', errorCode: 'VALIDATION_ERROR' }, 'x')).toBe('VALIDATION-TEXT');
    expect(errors.fieldErrorsOf(err)).toHaveLength(1);
  });

  it('maps an error code without a text, and a dependency that is down, to translated messages', () => {
    expect(errors.messageFor({ status: 409, message: '', errorCode: 'CONFLICT' }, 'x')).toBe('CONFLICT-TEXT');
    expect(errors.messageFor({ status: 503, message: 'down', errorCode: 'DOWNSTREAM_UNAVAILABLE' }, 'x')).toBe('UNAVAILABLE-TEXT');
    expect(errors.messageFor({ status: 500, message: '' }, 'x')).toBe('SERVER-TEXT');
  });

  it('recognises a stale lock version', () => {
    expect(errors.isStale({ status: 409, message: 'The fee schedule was changed by someone else; reload it and try again' })).toBe(true);
    expect(errors.isStale({ status: 409, message: 'Another rule of the same scope is already in force' })).toBe(false);
    expect(errors.isStale({ status: 400, message: 'was changed by someone else' })).toBe(false);
  });
});
