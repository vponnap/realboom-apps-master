import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { ClassCommission } from './class-commissions.models';
import { TrainCommissionService } from './class-commissions.service';
import { capFor, diffCommission, maxValueFor } from './class-commissions.utils';

const URL = `${TRAIN_ADMIN_URL}/class-commissions`;

describe('TrainCommissionService', () => {
  let service: TrainCommissionService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainCommissionService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('lists the rules', () => {
    let count = 0;
    service.list().subscribe((rows) => (count = rows.length));
    http.expectOne(URL).flush({ success: true, responseObject: [{ id: 1 }, { id: 2 }] });
    expect(count).toBe(2);
  });

  it('wraps the create body and upper-cases the class code', () => {
    service.create({ class_code: ' 3a ', commission_type: 'flat', commission_amount: { code: 'INR', value: 10 } }).subscribe();
    const req = http.expectOne(URL);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ requestObject: { class_code: '3A', commission_type: 'flat', commission_amount: { code: 'INR', value: 10 } } });
    req.flush({ success: true, responseObject: { id: 3 } });
  });

  it('patches only what it is given, wrapped', () => {
    service.update(5, { commission_value: 12 }).subscribe();
    const req = http.expectOne(`${URL}/5`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ requestObject: { commission_value: 12 } });
    req.flush({ success: true, message: 'Updated' });
  });

  it('deletes by id', () => {
    service.remove(9).subscribe();
    const req = http.expectOne(`${URL}/9`);
    expect(req.request.method).toBe('DELETE');
    req.flush({ success: true, message: 'Deleted' });
  });

  it('surfaces a 409 duplicate message', () => {
    let error: UnwrappedError | undefined;
    service.create({ class_code: 'SL', commission_type: 'flat', commission_amount: { code: 'INR', value: 1 } }).subscribe({ error: (e: UnwrappedError) => (error = e) });
    http.expectOne(URL).flush({ success: false, message: 'Class code already exists' }, { status: 409, statusText: 'Conflict' });
    expect(error?.status).toBe(409);
    expect(error?.message).toBe('Class code already exists');
  });
});

describe('class commission utils', () => {
  const original: ClassCommission = {
    id: 1, class_code: '3A', commission_type: 'flat', commission_value: null, commission_amount: { code: 'INR', value: 10 }, description: 'x', updated_at: null,
  };

  it('caps AC at 40, non-AC at 20 and leaves unknown classes uncapped', () => {
    expect(capFor('3a')).toBe(40);
    expect(capFor('SL')).toBe(20);
    expect(capFor('ZZ')).toBeNull();
  });

  it('applies 100 for percentages on top of the class cap', () => {
    expect(maxValueFor('3A', 'percentage')).toBe(40);
    expect(maxValueFor('ZZ', 'percentage')).toBe(100);
    expect(maxValueFor('ZZ', 'flat')).toBeNull();
  });

  it('diffs only the changed fields', () => {
    const inr = (value: number | null) => ({ code: 'INR', value });
    expect(diffCommission(original, { class_code: '3A', commission_type: 'flat', commission_value: null, commission_amount: inr(10), description: 'x' }, 'INR')).toEqual({});
    expect(diffCommission(original, { class_code: '3A', commission_type: 'flat', commission_value: null, commission_amount: inr(15), description: 'x' }, 'INR'))
      .toEqual({ commission_amount: inr(15) });
    // a legacy flat row (bare commission_value) compares in the fallback currency
    const legacy: ClassCommission = { ...original, commission_amount: null, commission_value: 10 };
    expect(diffCommission(legacy, { class_code: '3A', commission_type: 'flat', commission_value: null, commission_amount: inr(10), description: 'x' }, 'INR')).toEqual({});
    // switching to flat always sends the amount; an empty amount sends nothing
    const pct: ClassCommission = { ...original, commission_type: 'percentage', commission_value: 10, commission_amount: null };
    expect(diffCommission(pct, { class_code: '3A', commission_type: 'flat', commission_value: 10, commission_amount: inr(10), description: 'x' }, 'INR'))
      .toEqual({ commission_type: 'flat', commission_amount: inr(10) });
    expect(diffCommission(original, { class_code: '3A', commission_type: 'flat', commission_value: null, commission_amount: inr(null), description: 'x' }, 'INR')).toEqual({});
    expect(diffCommission(original, { class_code: '3A', commission_type: 'percentage', commission_value: 12, commission_amount: null, description: 'y' }, 'INR')).toEqual({
      commission_type: 'percentage',
      commission_value: 12,
      description: 'y',
    });
  });
});
