import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { buttonsLabelled, configureScreen } from '../../../testing/franchise-admin.testing';
import { DriverSubscription, DriverSubscriptionCharge, DriverSubscriptionPlan, SubscriptionPage } from '../driver-subscriptions.models';
import { DriverSubscriptionsService } from '../driver-subscriptions.service';
import { DriverSubscriptionsScreen } from './driver-subscriptions';

const service = { listPlans: vi.fn(), createPlan: vi.fn(), updatePlan: vi.fn(), listSubscriptions: vi.fn(), listCharges: vi.fn() };
const notifier = { success: vi.fn(), error: vi.fn() };

const ALL = ['DRIVER_SUBSCRIPTION_PLAN_LIST', 'DRIVER_SUBSCRIPTION_PLAN_CREATE', 'DRIVER_SUBSCRIPTION_PLAN_UPDATE', 'DRIVER_SUBSCRIPTION_LIST',
  'DRIVER_SUBSCRIPTION_CHARGE_LIST'];

const plan = (over: Partial<DriverSubscriptionPlan> = {}): DriverSubscriptionPlan => ({
  id: 'p1', franchiseId: null, name: 'Daily pass', period: 'DAILY', price: { code: 'INR', value: 100 }, cashbackPercent: 50, active: true,
  effectiveFrom: '2026-11-01', effectiveTo: null, version: 1, ...over,
});

const subscription = (over: Partial<DriverSubscription> = {}): DriverSubscription => ({
  id: 's1', driverUserId: 'drv-1', franchiseId: 'f1', planId: 'p1', planName: 'Daily pass', nextPlanId: 'p2', period: 'DAILY',
  price: { code: 'INR', value: 100 }, status: 'BLOCKED_DUES', autoRenew: true, currentPeriodStart: '2026-11-09', currentPeriodEnd: '2026-11-10',
  validUntil: '2026-11-09T18:30:00Z', blockedReason: 'DUES_LIMIT', updatedAt: '2026-11-09T18:30:00Z', ...over,
});

const charge = (over: Partial<DriverSubscriptionCharge> = {}): DriverSubscriptionCharge => ({
  id: 'c1', periodStart: '2026-11-09', periodEnd: '2026-11-10', amount: { code: 'INR', value: 100 }, cashbackAmount: { code: 'INR', value: 50 },
  status: 'CHARGED', cashbackDueOn: '2026-11-10', cashbackStatus: 'PENDING', cashbackCreditedAt: null, chargedAt: '2026-11-09T00:01:00Z', ...over,
});

const pageOf = <T>(items: T[], total = items.length): SubscriptionPage<T> => ({ items, page: 0, size: 20, total });

async function create(privileges = ALL) {
  await configureScreen(DriverSubscriptionsScreen, {}, privileges, notifier, [{ provide: DriverSubscriptionsService, useValue: service }]);
  const fixture = TestBed.createComponent(DriverSubscriptionsScreen);
  fixture.detectChanges();
  return { fixture, screen: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
}

describe('DriverSubscriptionsScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.listPlans.mockReturnValue(of([plan(), plan({ id: 'p2', franchiseId: 'f1', name: 'Weekly', period: 'WEEKLY', active: false })]));
    service.createPlan.mockReturnValue(of(plan()));
    service.updatePlan.mockReturnValue(of(plan()));
    service.listSubscriptions.mockReturnValue(of(pageOf([subscription(), subscription({ id: 's2', franchiseId: null, status: 'ACTIVE', blockedReason: null, validUntil: null, nextPlanId: null })])));
    service.listCharges.mockReturnValue(of(pageOf([charge(), charge({ id: 'c2', status: 'QUEUED', cashbackStatus: 'CREDITED', cashbackCreditedAt: '2026-11-10T01:00:00Z' })])));
  });

  it('opens on the plans and lists them with their period and cashback', async () => {
    const { screen, el } = await create();
    expect(screen.tab()).toBe('plans');
    expect(service.listPlans).toHaveBeenCalledWith('', false);
    expect(service.listSubscriptions).not.toHaveBeenCalled();
    expect(el.querySelectorAll('[data-testid="plans-table"] tbody tr')).toHaveLength(2);
    expect(el.textContent).toContain('adminFranchise.driverSubscriptions.fields.wholeOrganization');
    expect(screen.enumLabel(screen.periodKeys, 'WEEKLY')).toBe('adminFranchise.enums.subscriptionPeriod.WEEKLY');
    expect(screen.enumLabel(screen.periodKeys, 'YEARLY')).toBe('YEARLY');
    expect(screen.enumLabel(screen.periodKeys, null)).toBe('');
  });

  it('shows add and edit only with their privileges', async () => {
    const full = await create();
    expect(full.el.querySelector('[data-testid="new-plan"]')).not.toBeNull();
    expect(buttonsLabelled(full.el, 'adminShared.buttons.edit')).toHaveLength(2);
    TestBed.resetTestingModule();
    const viewOnly = await create(['DRIVER_SUBSCRIPTION_PLAN_LIST']);
    expect(viewOnly.el.querySelectorAll('[data-testid="plans-table"] tbody tr')).toHaveLength(2);
    expect(viewOnly.el.querySelector('[data-testid="new-plan"]')).toBeNull();
    expect(buttonsLabelled(viewOnly.el, 'adminShared.buttons.edit')).toHaveLength(0);
    expect(viewOnly.el.querySelector('[data-testid="tab-subscriptions"]')).toBeNull();
  });

  it('opens on the subscriptions for someone who may only see those', async () => {
    const { screen, el } = await create(['DRIVER_SUBSCRIPTION_LIST']);
    expect(screen.tab()).toBe('subscriptions');
    expect(service.listPlans).not.toHaveBeenCalled();
    expect(service.listSubscriptions).toHaveBeenCalledWith({ status: '', franchiseId: '', driverUserId: '' }, 0, 20);
    expect(el.querySelector('[data-testid="tab-plans"]')).toBeNull();
    expect(buttonsLabelled(el, 'adminFranchise.driverSubscriptions.charges.open')).toHaveLength(0);
  });

  it('adds a plan from the form with the defaults of a daily plan', async () => {
    const { screen, fixture, el } = await create();
    screen.openCreate();
    fixture.detectChanges();
    expect(el.querySelector('[data-testid="plan-form"]')).not.toBeNull();
    expect(screen.planForm.getRawValue()).toMatchObject({ period: 'DAILY', price: '100', currency: 'INR', cashbackPercent: 50, active: true });
    screen.planForm.patchValue({ name: 'Daily pass', franchiseId: 'f1' });
    screen.savePlan();
    expect(service.createPlan).toHaveBeenCalledWith({
      name: 'Daily pass', period: 'DAILY', price: { code: 'INR', value: 100 }, cashbackPercent: 50, active: true, franchiseId: 'f1',
    });
    expect(notifier.success).toHaveBeenCalledWith('adminFranchise.driverSubscriptions.plans.created');
    expect(screen.formOpen()).toBe(false);
    expect(service.listPlans).toHaveBeenCalledTimes(2);
  });

  it('does not send a form that is not valid and shows why', async () => {
    const { screen, fixture, el } = await create();
    screen.openCreate();
    screen.planForm.patchValue({ name: '', price: '0', currency: 'RUPEES', cashbackPercent: 101, effectiveFrom: '2026-12-01', effectiveTo: '2026-11-01' });
    screen.savePlan();
    fixture.detectChanges();
    expect(service.createPlan).not.toHaveBeenCalled();
    expect(screen.invalid('name')).toBe(true);
    expect(screen.invalid('price')).toBe(true);
    expect(screen.invalid('currency')).toBe(true);
    expect(screen.invalid('cashbackPercent')).toBe(true);
    expect(screen.invalid('active')).toBe(false);
    expect(el.querySelector('[data-testid="period-order"]')).not.toBeNull();
  });

  it('changes a plan without touching its period and franchise, sending its version', async () => {
    const { screen } = await create();
    const weekly = screen.plans()[1];
    screen.openEdit(weekly);
    expect(screen.planForm.controls.period.disabled).toBe(true);
    expect(screen.planForm.controls.franchiseId.disabled).toBe(true);
    screen.planForm.patchValue({ price: '90', active: true });
    screen.savePlan();
    expect(service.updatePlan).toHaveBeenCalledWith('p2', {
      name: 'Weekly', price: { code: 'INR', value: 90 }, cashbackPercent: 50, active: true, effectiveFrom: '2026-11-01', effectiveTo: null, version: 1,
    });
    expect(notifier.success).toHaveBeenCalledWith('adminFranchise.driverSubscriptions.plans.updated');
    screen.openCreate();
    expect(screen.planForm.controls.period.enabled).toBe(true);
    expect(screen.editing()).toBeNull();
  });

  it('reloads when someone else changed the plan meanwhile (stale version)', async () => {
    service.updatePlan.mockReturnValue(throwError(() => ({ status: 409, errorCode: 'CONFLICT', message: 'The plan was changed by someone else (stale version)' })));
    const { screen } = await create();
    screen.openEdit(screen.plans()[0]);
    screen.savePlan();
    expect(notifier.error).toHaveBeenCalled();
    expect(screen.formOpen()).toBe(false);
    expect(service.listPlans).toHaveBeenCalledTimes(2);
  });

  it('keeps the form open and says why when saving fails', async () => {
    service.createPlan.mockReturnValue(throwError(() => ({ status: 400, errorCode: 'INVALID', message: 'Cashback must be between 0 and 100' })));
    const { screen } = await create();
    screen.openCreate();
    screen.planForm.patchValue({ name: 'x' });
    screen.savePlan();
    expect(notifier.error).toHaveBeenCalledWith('Cashback must be between 0 and 100');
    expect(screen.formOpen()).toBe(true);
  });

  it('does not save twice or close while saving', async () => {
    const { screen } = await create();
    screen.openCreate();
    screen.planForm.patchValue({ name: 'x' });
    screen.saving.set(true);
    screen.savePlan();
    screen.closeForm();
    expect(service.createPlan).not.toHaveBeenCalled();
    expect(screen.formOpen()).toBe(true);
    screen.saving.set(false);
    screen.closeForm();
    expect(screen.formOpen()).toBe(false);
  });

  it('filters the plans and resets the filter', async () => {
    const { screen } = await create();
    screen.planFilter.patchValue({ franchiseId: 'f1', includeInactive: true });
    screen.loadPlans();
    expect(service.listPlans).toHaveBeenLastCalledWith('f1', true);
    screen.resetPlanFilter();
    expect(service.listPlans).toHaveBeenLastCalledWith('', false);
  });

  it('shows a failure to load the plans, and an empty answer', async () => {
    service.listPlans.mockReturnValue(throwError(() => ({ status: 500, message: '' })));
    const { screen } = await create();
    expect(screen.plansError()).not.toBe('');
    expect(screen.plans()).toEqual([]);
    service.listPlans.mockReturnValue(of(null));
    screen.loadPlans();
    expect(screen.plans()).toEqual([]);
    expect(screen.plansError()).toBe('');
  });

  it('lists the subscriptions when their tab is chosen, once, and the plans again on return', async () => {
    const { screen, fixture, el } = await create();
    screen.selectTab('subscriptions');
    fixture.detectChanges();
    expect(service.listSubscriptions).toHaveBeenCalledTimes(1);
    expect(el.querySelectorAll('[data-testid="subscriptions-table"] tbody tr')).toHaveLength(2);
    expect(el.textContent).toContain('adminFranchise.enums.blockedReason.DUES_LIMIT');
    expect(el.textContent).toContain('adminFranchise.driverSubscriptions.subscriptions.planChangePending');
    expect(el.textContent).toContain('adminFranchise.driverSubscriptions.fields.companyRun');
    screen.selectTab('plans');
    screen.selectTab('subscriptions');
    expect(service.listSubscriptions).toHaveBeenCalledTimes(1);
    service.listPlans.mockClear();
    screen.plans.set([]);
    screen.selectTab('plans');
    expect(service.listPlans).toHaveBeenCalledTimes(1);
  });

  it('filters and pages the subscriptions', async () => {
    const { screen } = await create();
    screen.selectTab('subscriptions');
    screen.subscriptionFilter.patchValue({ status: 'ACTIVE', driverUserId: 'drv-9' });
    screen.applySubscriptionFilter();
    expect(service.listSubscriptions).toHaveBeenLastCalledWith({ status: 'ACTIVE', franchiseId: '', driverUserId: 'drv-9' }, 0, 20);
    screen.goToSubscriptionsPage(3);
    expect(service.listSubscriptions).toHaveBeenLastCalledWith(expect.anything(), 2, 20);
    screen.changeSubscriptionsPageSize(50);
    expect(service.listSubscriptions).toHaveBeenLastCalledWith(expect.anything(), 0, 50);
    screen.resetSubscriptionFilter();
    expect(service.listSubscriptions).toHaveBeenLastCalledWith({ status: '', franchiseId: '', driverUserId: '' }, 0, 50);
    const calls = service.listSubscriptions.mock.calls.length;
    screen.subscriptionFilter.patchValue({ driverUserId: 'x'.repeat(65) });
    screen.applySubscriptionFilter();
    expect(service.listSubscriptions).toHaveBeenCalledTimes(calls);
  });

  it('shows a failure to load the subscriptions', async () => {
    service.listSubscriptions.mockReturnValue(throwError(() => ({ status: 503, errorCode: 'DOWNSTREAM_UNAVAILABLE', message: '' })));
    const { screen } = await create(['DRIVER_SUBSCRIPTION_LIST']);
    expect(screen.subscriptionsError()).not.toBe('');
    expect(screen.subscriptionsTotal()).toBe(0);
    service.listSubscriptions.mockReturnValue(of(null));
    screen.loadSubscriptions();
    expect(screen.subscriptions()).toEqual([]);
  });

  it('opens the charges of a subscription with the cashback pending or credited', async () => {
    const { screen, fixture, el } = await create();
    screen.selectTab('subscriptions');
    fixture.detectChanges();
    const open = buttonsLabelled(el, 'adminFranchise.driverSubscriptions.charges.open');
    expect(open).toHaveLength(2);
    open[0].click();
    fixture.detectChanges();
    expect(service.listCharges).toHaveBeenCalledWith('s1', 0, 20);
    expect(el.querySelectorAll('[data-testid="charges-table"] tbody tr')).toHaveLength(2);
    expect(el.textContent).toContain('₹50.00');
    expect(screen.charges().map((c) => screen.enumLabel(screen.cashbackKeys, c.cashbackStatus)))
      .toEqual(['adminFranchise.enums.cashbackStatus.PENDING', 'adminFranchise.enums.cashbackStatus.CREDITED']);
    expect(screen.enumLabel(screen.chargeKeys, 'QUEUED')).toBe('adminFranchise.enums.chargeStatus.QUEUED');
    expect(screen.chargeTones['QUEUED']).toBe('warning');
    expect(screen.cashbackTones['CREDITED']).toBe('success');
    screen.goToChargesPage(2);
    expect(service.listCharges).toHaveBeenLastCalledWith('s1', 1, 20);
    screen.changeChargesPageSize(100);
    expect(service.listCharges).toHaveBeenLastCalledWith('s1', 0, 100);
    screen.closeCharges();
    fixture.detectChanges();
    expect(el.querySelector('[data-testid="charges"]')).toBeNull();
    screen.loadCharges();
    expect(service.listCharges).toHaveBeenCalledTimes(3);
  });

  it('shows a failure to load the charges, and an empty answer', async () => {
    service.listCharges.mockReturnValue(throwError(() => ({ status: 500, message: '' })));
    const { screen } = await create();
    screen.openCharges(subscription());
    expect(screen.chargesError()).not.toBe('');
    expect(screen.charges()).toEqual([]);
    service.listCharges.mockReturnValue(of(null));
    screen.loadCharges();
    expect(screen.chargesTotal()).toBe(0);
  });
});
