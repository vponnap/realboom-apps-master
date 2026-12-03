import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../../core/services/auth.service';
import { CheckoutService, PurchaseCheckout } from '../../../core/services/checkout.service';
import { SelfRegistrationFeatures } from '../../../core/models/self-registration.models';
import { SelfRegistrationConfigService } from '../../../core/services/self-registration-config.service';
import { createComponent, host, refresh, textOf } from '../../../testing/component-test.utils';
import { Plan, PlanHistoryEntry, Subscription } from '../store.models';
import { StoreService } from '../store.service';
import { Plans } from './plans';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const plan = (id: string, over: Partial<Plan> = {}): Plan => ({
  id, name: `Plan ${id}`, durationDays: 90, price: { code: 'INR', value: 2999 }, active: true, tier: 'GOLD', tagline: 'Best value', benefits: ['Priority support'],
  contactViews: 10, unlimitedInterests: true, premiumSearchFilters: true, profileHighlight: false, relationshipManager: false, recommended: false,
  listPrice: null, discountPercent: null, ...over,
});
const future = new Date(Date.now() + 10 * 86_400_000).toISOString();
const sub = (over: Partial<Subscription> = {}): Subscription => ({ id: 's1', planId: 'a', planName: 'Plan a', startedAt: '2026-01-01T00:00:00Z', expiresAt: future, status: 'ACTIVE', ...over });
const entry = (id: string, over: Partial<PlanHistoryEntry> = {}): PlanHistoryEntry => ({
  id, planId: 'a', planName: 'Plan a', tier: 'GOLD', startedAt: '2026-01-01T00:00:00Z', expiresAt: '2026-04-01T00:00:00Z', status: 'EXPIRED', current: false,
  amount: { code: 'INR', value: 2999 }, contactViewsUsed: 3, contactViewsIncluded: 10, interestsSent: 5,
  messagesSent: 12, profileViewsReceived: 8, profilesSaved: 4, premiumSearches: 6, ...over,
});
const checkoutOf = (over: Partial<PurchaseCheckout> = {}): PurchaseCheckout => ({ transactionId: 't1', gatewayType: 'DEV', completionMode: 'AUTO_CONFIRM', ...over });

describe('Plans', () => {
  const store = { plans: vi.fn(), mine: vi.fn(), history: vi.fn(), purchase: vi.fn(), confirm: vi.fn(), cancel: vi.fn() };
  const checkout = { run: vi.fn() };
  const config = { features: vi.fn() };
  const features = (over: Partial<SelfRegistrationFeatures> = {}): SelfRegistrationFeatures => ({ registrationEnabled: true, passwordAtSignup: true, plansVisible: true, selfPurchase: true, ...over });
  const dialog = { confirm: vi.fn() };
  const toast = { success: vi.fn(), error: vi.fn(), info: vi.fn() };
  let fixture: ComponentFixture<Plans>;
  let cmp: Plans;

  function open(): void {
    fixture = createComponent(Plans, {
      providers: [
        { provide: StoreService, useValue: store },
        { provide: CheckoutService, useValue: checkout },
        { provide: SelfRegistrationConfigService, useValue: config },
        { provide: AuthService, useValue: { currentUser: { name: 'Asha', email: 'a@b.com' } } },
        { provide: RouAppDialogService, useValue: dialog },
        { provide: RouNotificationService, useValue: toast },
      ],
    });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }
  /** Lets the purchase's async checkout leg finish. */
  const flush = () => new Promise<void>((resolve) => setTimeout(resolve, 0));

  beforeEach(() => {
    TestBed.resetTestingModule();
    for (const m of [...Object.values(store), checkout.run, dialog.confirm, toast.success, toast.error, toast.info]) m.mockReset();
    store.plans.mockReturnValue(of([plan('a'), plan('b', { recommended: true, listPrice: { code: 'INR', value: 3999 }, discountPercent: 25, durationDays: 30, tier: null, tagline: null, contactViews: -1, unlimitedInterests: false })]));
    store.mine.mockReturnValue(of(null));
    store.history.mockReturnValue(of([]));
    config.features.mockReset();
    config.features.mockReturnValue(of(features()));
  });

  describe('view-only plans', () => {
    it('shows no Buy or Extend button and explains that staff assign the plan while purchase is off', () => {
      config.features.mockReturnValue(of(features({ selfPurchase: false })));
      open();
      expect(cmp.canBuy).toBe(false);
      expect(host(fixture).querySelectorAll('.plan')).toHaveLength(2);
      expect(host(fixture).querySelector('.plan .btn-primary')).toBeNull();
      expect(textOf(host(fixture).querySelector('[data-testid="plans-view-only"]'))).toContain('contact your relationship manager or agent');
    });

    it('stays view-only when the settings cannot be read (the safe answer)', () => {
      config.features.mockReturnValue(of({ registrationEnabled: false, passwordAtSignup: true, plansVisible: true, selfPurchase: false }));
      open();
      expect(host(fixture).querySelector('[data-testid="plans-view-only"]')).not.toBeNull();
    });

    it('hides the plan cards when the deployment does not show plans yet', () => {
      config.features.mockReturnValue(of(features({ selfPurchase: false, plansVisible: false })));
      open();
      expect(host(fixture).querySelectorAll('.plan')).toHaveLength(0);
    });

    it('keeps the Buy button when purchase is switched on', () => {
      open();
      expect(cmp.canBuy).toBe(true);
      expect(host(fixture).querySelector('[data-testid="plans-view-only"]')).toBeNull();
      expect(host(fixture).querySelector('.plan .btn-primary')).not.toBeNull();
    });
  });

  it('lists the plans with price, length, per-month price, ribbon and benefit lines', () => {
    open();
    const cards = host(fixture).querySelectorAll('.plan');
    expect(cards).toHaveLength(2);
    expect(textOf(cards[0].querySelector('h3'))).toBe('Plan a');
    expect(textOf(cards[0].querySelector('.plan__price'))).toContain('₹2,999');
    expect(textOf(cards[0].querySelector('.plan__duration'))).toBe('3 months');
    expect(cards[0].querySelector('.plan__permonth')).not.toBeNull();
    expect(cards[0].querySelector('.plan__ribbon')).toBeNull();
    expect(textOf(cards[0].querySelector('.plan__benefits'))).toContain('Priority support');
    expect(cards[1].querySelector('.plan__ribbon')).not.toBeNull();
    expect(textOf(cards[1].querySelector('.plan__was'))).toContain('₹3,999');
    expect(cards[1].querySelector('.plan__save')).not.toBeNull();
    expect(cards[1].querySelector('.plan__permonth')).toBeNull();
    expect(cmp.trackPlan(0, cmp.plans[1])).toBe('b');
    expect(cmp.benefitsOf(cmp.plans[0]).length).toBeGreaterThan(4);
  });

  it('shows the current subscription, days left, and marks the current plan', () => {
    store.mine.mockReturnValue(of(sub()));
    open();
    expect(cmp.active).toBe(true);
    expect(cmp.remainingDays).toBeGreaterThanOrEqual(9);
    expect(host(fixture).querySelector('.plans-current')).not.toBeNull();
    expect(textOf(host(fixture).querySelector('.plans-current h2'))).toBe('Plan a');
    expect(host(fixture).querySelector('.plan--current')).not.toBeNull();
    expect(cmp.isCurrent(cmp.plans[0])).toBe(true);
    expect(cmp.isCurrent(cmp.plans[1])).toBe(false);
  });

  it('shows an ended subscription without a cancel button', () => {
    store.mine.mockReturnValue(of(sub({ status: 'EXPIRED' })));
    open();
    expect(cmp.active).toBe(false);
    expect(host(fixture).querySelector('.plans-current button')).toBeNull();
    expect(host(fixture).querySelector('.plans-current__badge--off')).not.toBeNull();
  });

  it('shows the plan history with usage, and tolerates a history that cannot be read', () => {
    store.history.mockReturnValue(of([entry('h1', { current: true }), entry('h2', { contactViewsIncluded: -1, amount: null })]));
    open();
    const items = host(fixture).querySelectorAll('.history-item');
    expect(items).toHaveLength(2);
    expect(items[0].classList.contains('history-item--current')).toBe(true);
    expect(textOf(items[0])).toContain('₹2,999');
    // everything used inside the plan's dates, not only contacts and interests
    expect(textOf(items[0].querySelector('[data-testid="usage-messages"]'))).toBe('12 messages sent');
    expect(textOf(items[0].querySelector('[data-testid="usage-views"]'))).toBe('8 profile views received');
    expect(textOf(items[0].querySelector('[data-testid="usage-saved"]'))).toBe('4 profiles saved');
    expect(textOf(items[0].querySelector('[data-testid="usage-searches"]'))).toBe('6 premium searches');
    expect(cmp.trackHistory(0, cmp.history[0])).toBe('h1');

    TestBed.resetTestingModule();
    store.history.mockReturnValue(throwError(() => new Error('x')));
    open();
    expect(cmp.history).toEqual([]);
    expect(cmp.failed).toBe(false);
  });

  it('shows empty and failed states', () => {
    store.plans.mockReturnValue(of([]));
    open();
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    store.plans.mockReturnValueOnce(throwError(() => new Error('x')));
    cmp.load();
    refresh(fixture);
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
  });

  it('buys a plan that needs no gateway step and activates it', async () => {
    store.purchase.mockReturnValue(of(checkoutOf()));
    checkout.run.mockResolvedValue({ outcome: 'completed' });
    store.confirm.mockReturnValue(of(sub({ planName: 'Plan b' })));
    open();
    cmp.buy(cmp.plans[1]);
    await flush();
    expect(store.purchase).toHaveBeenCalledWith('b');
    expect(checkout.run).toHaveBeenCalledWith(expect.objectContaining({ transactionId: 't1' }), 'Plan b', { name: 'Asha', email: 'a@b.com', phone: undefined }, expect.any(String));
    expect(store.confirm).toHaveBeenCalledWith('t1');
    expect(cmp.subscription?.planName).toBe('Plan b');
    expect(toast.success).toHaveBeenCalled();
    expect(cmp.buyingId).toBeNull();
    expect(cmp.purchase.stage).toBe('idle');
  });

  it('ignores a second buy while one is running', () => {
    store.purchase.mockReturnValue(of(checkoutOf()));
    checkout.run.mockReturnValue(new Promise(() => undefined));
    open();
    cmp.buy(cmp.plans[0]);
    cmp.buy(cmp.plans[1]);
    expect(store.purchase).toHaveBeenCalledTimes(1);
  });

  it('shows an error when the purchase cannot be started', () => {
    store.purchase.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.buy(cmp.plans[0]);
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.buyingId).toBeNull();
  });

  it('waits for the member when the gateway opened in another tab, then confirms or abandons', async () => {
    store.purchase.mockReturnValue(of(checkoutOf({ completionMode: 'REDIRECT' })));
    checkout.run.mockResolvedValue({ outcome: 'awaiting' });
    store.confirm.mockReturnValue(of(sub()));
    open();
    cmp.buy(cmp.plans[0]);
    await flush();
    refresh(fixture);
    expect(cmp.purchase.stage).toBe('awaiting');
    expect(host(fixture).querySelector('.plans-wait')).not.toBeNull();
    cmp.abandon();
    expect(cmp.purchase.stage).toBe('idle');
    expect(cmp.buyingId).toBeNull();

    cmp.buy(cmp.plans[0]);
    await flush();
    cmp.confirmAwaiting();
    expect(store.confirm).toHaveBeenCalledWith('t1');
    cmp.confirmAwaiting();
    expect(store.confirm).toHaveBeenCalledTimes(1);
  });

  it('tells the member when they cancel the payment, and shows gateway failures as sent', async () => {
    store.purchase.mockReturnValue(of(checkoutOf()));
    open();
    checkout.run.mockResolvedValueOnce({ outcome: 'cancelled', message: 'customerApp.store.checkout.cancelled' });
    cmp.buy(cmp.plans[0]);
    await flush();
    expect(toast.info).toHaveBeenCalled();
    expect(cmp.buyingId).toBeNull();

    checkout.run.mockResolvedValueOnce({ outcome: 'cancelled' });
    cmp.buy(cmp.plans[0]);
    await flush();
    expect(toast.info).toHaveBeenCalledTimes(2);

    checkout.run.mockResolvedValueOnce({ outcome: 'failed', message: 'Card declined by bank' });
    cmp.buy(cmp.plans[0]);
    await flush();
    expect(toast.error).toHaveBeenLastCalledWith('Card declined by bank');

    checkout.run.mockResolvedValueOnce({ outcome: 'failed', message: 'customerApp.store.checkout.unavailable' });
    cmp.buy(cmp.plans[0]);
    await flush();
    expect(toast.error).toHaveBeenLastCalledWith(expect.not.stringContaining('customerApp.'));

    checkout.run.mockResolvedValueOnce({ outcome: 'unsupported' });
    cmp.buy(cmp.plans[0]);
    await flush();
    expect(toast.error).toHaveBeenCalledTimes(3);
  });

  it('shows an error when the server cannot confirm the payment', async () => {
    store.purchase.mockReturnValue(of(checkoutOf()));
    checkout.run.mockResolvedValue({ outcome: 'completed' });
    store.confirm.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.buy(cmp.plans[0]);
    await flush();
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.purchase.stage).toBe('idle');
  });

  it('cancels the subscription only after confirming', () => {
    store.mine.mockReturnValue(of(sub()));
    store.cancel.mockReturnValue(of(sub({ status: 'CANCELLED' })));
    open();
    dialog.confirm.mockReturnValueOnce(of(false));
    cmp.cancelSubscription();
    expect(store.cancel).not.toHaveBeenCalled();
    dialog.confirm.mockReturnValueOnce(of(true));
    cmp.cancelSubscription();
    expect(cmp.subscription?.status).toBe('CANCELLED');
    expect(toast.success).toHaveBeenCalled();
    expect(cmp.cancelling).toBe(false);
  });

  it('reports a failed cancellation', () => {
    store.mine.mockReturnValue(of(sub()));
    store.cancel.mockReturnValue(throwError(() => new Error('x')));
    dialog.confirm.mockReturnValue(of(true));
    open();
    cmp.cancelSubscription();
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.subscription?.status).toBe('ACTIVE');
  });
});
