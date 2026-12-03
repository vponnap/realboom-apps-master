const indexed = (rows: unknown[]) => ({ requestType: 'LIST', success: true, errors: [], object: { content: rows.map(payload => ({ payload })), totalElements: rows.length } });
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DriverSubscriptionsService } from './driver-subscriptions.service';
import { FRANCHISE_URL } from './franchise-admin.constants';

const ok = <T>(responseObject: T) => ({ success: true, message: 'Success', responseObject });
const PAGE = { items: [], page: 0, size: 20, total: 0 };

describe('DriverSubscriptionsService', () => {
  let service: DriverSubscriptionsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(DriverSubscriptionsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists indexed plans of a franchise including inactive plans when requested', () => {
 let result: unknown;
 service.listPlans(' f1 ', true).subscribe(value => result = value);
 const req = http.expectOne(request => request.url.endsWith('/FRANCHISE_DRIVER_SUBSCRIPTION_PLAN/getall'));
 expect(req.request.body.searchQuery.group.group).toEqual([{ field: 'text14', operator: 'EQ', value: 'f1' }]);
 req.flush(indexed([{ id: 'p1' }])); expect(result).toEqual([{ id: 'p1' }]);
});

  it('leaves a blank franchise out and defaults to active plans', () => {
 service.listPlans('', false).subscribe();
 const req = http.expectOne(request => request.url.endsWith('/FRANCHISE_DRIVER_SUBSCRIPTION_PLAN/getall'));
 expect(req.request.body.searchQuery.group.group).toEqual([{ field: 'text3', operator: 'EQ', value: 'true' }]);
 req.flush(indexed([]));
});

  it('creates a plan and changes one, wrapping the body as requestObject', () => {
    const create = { name: 'Daily', period: 'DAILY' as const, price: { code: 'INR', value: 100 }, cashbackPercent: 50, active: true };
    service.createPlan(create).subscribe();
    const post = http.expectOne(`${FRANCHISE_URL}/driver-subscription-plans`);
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toEqual({ requestObject: create });
    post.flush(ok({ id: 'p1' }));

    const update = { name: 'Daily', price: { code: 'INR', value: 90 }, cashbackPercent: 40, active: false, effectiveFrom: '2026-11-01', effectiveTo: null, version: 2 };
    service.updatePlan('p/1', update).subscribe();
    const put = http.expectOne(`${FRANCHISE_URL}/driver-subscription-plans/p%2F1`);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ requestObject: update });
    put.flush(ok({ id: 'p/1' }));
  });

  it('lists indexed subscriptions with zero-based pages and nonblank filters', () => {
 let result: unknown;
 service.listSubscriptions({ status: 'BLOCKED_DUES', franchiseId: ' ', driverUserId: ' d1 ' }, -1, 50).subscribe(value => result = value);
 const req = http.expectOne(request => request.url.endsWith('/FRANCHISE_DRIVER_SUBSCRIPTION/getall'));
 expect(req.request.body).toEqual(expect.objectContaining({ pageNo: 0, pageSize: 50 }));
 expect(req.request.body.searchQuery.group.group).toEqual([
  { field: 'text4', operator: 'EQ', value: 'BLOCKED_DUES' }, { field: 'text1', operator: 'EQ', value: 'd1' },
 ]);
 req.flush(indexed([])); expect(result).toEqual({ items: [], page: 0, size: 50, total: 0 });
});

  it('lists indexed charges scoped to the chosen subscription', () => {
 service.listCharges('s 1', 2, 20).subscribe();
 const req = http.expectOne(request => request.url.endsWith('/FRANCHISE_DRIVER_SUBSCRIPTION_CHARGE/getall'));
 expect(req.request.body).toEqual(expect.objectContaining({ pageNo: 2, pageSize: 20 }));
 expect(req.request.body.searchQuery.group.group).toEqual([{ field: 'text12', operator: 'EQ', value: 's 1' }]);
 req.flush(indexed([]));
});
});
