import { FormControl, FormGroup } from '@angular/forms';
import { PlanFormValue, periodOrderValidator, planCreateRequest, planFormValue, planUpdateRequest, positiveAmountValidator } from './driver-subscriptions.helpers';
import { DriverSubscriptionPlan } from './driver-subscriptions.models';

const form = (over: Partial<PlanFormValue> = {}): PlanFormValue => ({
  franchiseId: '', name: ' Daily ', period: 'DAILY', price: '100', currency: ' inr ', cashbackPercent: 50, active: true, effectiveFrom: '',
  effectiveTo: '', ...over,
});

const plan = (over: Partial<DriverSubscriptionPlan> = {}): DriverSubscriptionPlan => ({
  id: 'p1', franchiseId: 'f1', name: 'Weekly', period: 'WEEKLY', price: { code: 'USD', value: 600 }, cashbackPercent: 40, active: true,
  effectiveFrom: '2026-11-01', effectiveTo: null, version: 3, ...over,
});

describe('driver subscription helpers', () => {
  it('builds a new plan, leaving out the blank franchise and dates', () => {
    expect(planCreateRequest(form())).toEqual({
      name: 'Daily', period: 'DAILY', price: { code: 'INR', value: 100 }, cashbackPercent: 50, active: true,
    });
    expect(planCreateRequest(form({ franchiseId: ' f1 ', effectiveFrom: '2026-11-10', effectiveTo: '2026-12-31', price: '99.50' }))).toEqual({
      name: 'Daily', period: 'DAILY', price: { code: 'INR', value: 99.5 }, cashbackPercent: 50, active: true, franchiseId: 'f1',
      effectiveFrom: '2026-11-10', effectiveTo: '2026-12-31',
    });
  });

  it('builds a change with the version and keeps the start day when it was cleared', () => {
    expect(planUpdateRequest(plan(), form({ effectiveFrom: '', effectiveTo: '', active: false }))).toEqual({
      name: 'Daily', price: { code: 'INR', value: 100 }, cashbackPercent: 50, active: false, effectiveFrom: '2026-11-01', effectiveTo: null, version: 3,
    });
    expect(planUpdateRequest(plan(), form({ effectiveFrom: '2026-11-05', effectiveTo: '2026-11-30' }))).toMatchObject({
      effectiveFrom: '2026-11-05', effectiveTo: '2026-11-30',
    });
  });

  it('shows a plan in the form, the default currency for an amount without one', () => {
    expect(planFormValue(plan(), 'INR')).toEqual({
      franchiseId: 'f1', name: 'Weekly', period: 'WEEKLY', price: '600', currency: 'USD', cashbackPercent: 40, active: true,
      effectiveFrom: '2026-11-01', effectiveTo: '',
    });
    expect(planFormValue(plan({ franchiseId: null, price: { code: '', value: null }, effectiveTo: '2026-12-01' }), 'INR')).toMatchObject({
      franchiseId: '', price: '', currency: 'INR', effectiveTo: '2026-12-01',
    });
  });

  it('refuses a zero price but not a blank one (required handles that)', () => {
    expect(positiveAmountValidator(new FormControl('0'))).toEqual({ positive: true });
    expect(positiveAmountValidator(new FormControl('0.00'))).toEqual({ positive: true });
    expect(positiveAmountValidator(new FormControl('1'))).toBeNull();
    expect(positiveAmountValidator(new FormControl(''))).toBeNull();
    expect(positiveAmountValidator(new FormControl(null))).toBeNull();
  });

  it('refuses an end day before the start day', () => {
    const group = (from: string, to: string) => new FormGroup({ effectiveFrom: new FormControl(from), effectiveTo: new FormControl(to) });
    expect(periodOrderValidator(group('2026-11-10', '2026-11-09'))).toEqual({ periodOrder: true });
    expect(periodOrderValidator(group('2026-11-10', '2026-11-10'))).toBeNull();
    expect(periodOrderValidator(group('', '2026-11-09'))).toBeNull();
    expect(periodOrderValidator(group('2026-11-10', ''))).toBeNull();
    expect(periodOrderValidator(new FormGroup({}))).toBeNull();
  });
});
