import { RouSharedLibModule } from 'rou-shared-lib';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { PendingCustomer, SubscriptionPlan } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { ToastService } from '../shared/services/toast-service';
import { Activations } from './activations';
import { ACTIVATION_I18N, buildPendingCustomerColumns } from './activations.constants';

const CUSTOMER = {
  userId: 'u1',
  fullName: 'Asha',
  email: 'asha@x.com',
  phoneNumber: '+911234567890',
  registeredAt: '2026-01-05T10:00:00',
  onboardingFeeAmount: { code: 'INR', value: 500 },
  collectedAmount: null,
} as unknown as PendingCustomer;

const PLAN = (id: string, active = true, price = 900) =>
  ({
    id,
    name: `Plan ${id}`,
    tier: 'GOLD',
    price: { code: 'INR', value: price },
    durationDays: 90,
    active,
    benefits: [],
    contactViews: 0,
    unlimitedInterests: true,
    premiumSearchFilters: false,
    profileHighlight: false,
    relationshipManager: false,
  }) as unknown as SubscriptionPlan;

describe('Activations', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let toast: { success: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;
  let fixture: ComponentFixture<Activations>;

  function create(): Activations {
    TestBed.configureTestingModule({
      declarations: [Activations],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule, RouSharedLibModule],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    fixture = TestBed.createComponent(Activations);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub(new Set(['MATRIMONY_CUSTOMER_ACTIVATE']));
    api = {
      get: vi.fn((path: string) =>
        path.includes('pending-activation')
          ? of({ content: [CUSTOMER], last: false, totalElements: 15 })
          : of({ content: [PLAN('p1'), PLAN('p2', false)] }),
      ),
      post: vi.fn().mockReturnValue(of({})),
    };
    toast = { success: vi.fn() };
  });

  it('loads pending customers and only active plans', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/customers/pending-activation', { page: 0, size: 10 });
    expect(api.get).toHaveBeenCalledWith('/ops/subscription-plans', { page: 0, size: 50 });
    expect(page.customers).toEqual([CUSTOMER]);
    expect(page.hasMore).toBe(true);
    expect(page.totalItems).toBe(15);
    expect(page.plans.map((p) => p.id)).toEqual(['p1']);
  });

  it('keeps going with no plans when the plans cannot be read, and stops loading on a list error', () => {
    api.get.mockImplementation((path: string) => throwError(() => new Error(path)));
    const page = create();
    expect(page.plans).toEqual([]);
    expect(page.loading).toBe(false);
    expect(page.customers).toEqual([]);
  });

  it('pages and resizes', () => {
    const page = create();
    page.goToPage(2);
    expect(api.get).toHaveBeenLastCalledWith('/ops/customers/pending-activation', { page: 2, size: 10 });
    page.changeSize(50);
    expect(api.get).toHaveBeenLastCalledWith('/ops/customers/pending-activation', { page: 0, size: 50 });
  });

  it('narrows the queue to one source from the first page, and back to everyone', () => {
    const page = create();
    page.goToPage(2);
    page.filterBySource('SELF');
    expect(page.sourceFilter).toBe('SELF');
    expect(page.page).toBe(0);
    expect(api.get).toHaveBeenLastCalledWith('/ops/customers/pending-activation', { page: 0, size: 10, source: 'SELF' });

    const calls = api.get.mock.calls.length;
    page.filterBySource('SELF');
    expect(api.get.mock.calls.length).toBe(calls);

    page.filterBySource(null);
    expect(api.get).toHaveBeenLastCalledWith('/ops/customers/pending-activation', { page: 0, size: 10 });
  });

  it('explains that a self-registered customer has paid nothing yet, instead of quoting a fee or an agent', () => {
    const page = create();
    page.select({ ...CUSTOMER, registrationSource: 'SELF', collectedDetails: null });
    fixture.componentRef.changeDetectorRef.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="self-registered-note"]')).not.toBeNull();

    page.select({ ...CUSTOMER, registrationSource: 'AGENT', collectedDetails: null });
    fixture.componentRef.changeDetectorRef.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="self-registered-note"]')).toBeNull();
  });

  it('selecting a customer prefills the onboarding fee and clears the form', () => {
    const page = create();
    page.errorMessage = 'old';
    page.select(CUSTOMER);
    expect(page.selected).toBe(CUSTOMER);
    expect(page.errorMessage).toBeNull();
    expect(page.form.getRawValue()).toEqual({ paymentReference: '', amountReceived: 500, planId: '' });
  });

  it('prefers the collected amount, and leaves the amount empty when there is no fee', () => {
    const page = create();
    page.select({ ...CUSTOMER, collectedAmount: { code: 'INR', value: 300 } });
    expect(page.form.getRawValue().amountReceived).toBe(300);
    page.select({ ...CUSTOMER, onboardingFeeAmount: { code: 'INR', value: 0 } });
    expect(page.form.getRawValue().amountReceived).toBeNull();
  });

  it('enters and sends the amount in the fee currency, and still reads a legacy bare-number fee', () => {
    const page = create();
    page.select({ ...CUSTOMER, onboardingFeeAmount: { code: 'USD', value: 20 } });
    expect(page.selectedCurrency).toBe('USD');
    page.form.patchValue({ paymentReference: 'UTR' });
    page.submit();
    expect(api.post).toHaveBeenLastCalledWith('/ops/customers/u1/activate', {
      paymentReference: 'UTR', amountReceived: { code: 'USD', value: 20 }, planId: null,
    });
    page.select({ ...CUSTOMER, onboardingFeeAmount: 750 as never });
    expect(page.hasOnboardingFee(page.selected!)).toBe(true);
    expect(page.form.getRawValue().amountReceived).toBe(750);
    expect(page.selectedCurrency).toBe('INR');
  });

  it('choosing a plan fixes the amount to its price and locks the field; clearing frees it', () => {
    const page = create();
    page.select(CUSTOMER);
    page.form.controls.planId.setValue('p1');
    page.onPlanChange();
    expect(page.chosenPlan?.id).toBe('p1');
    expect(page.form.controls.amountReceived.value).toBe(900);
    expect(page.form.controls.amountReceived.disabled).toBe(true);
    expect(page.chosenBenefits.length).toBeGreaterThan(0);
    page.form.controls.planId.setValue('');
    page.onPlanChange();
    expect(page.chosenPlan).toBeNull();
    expect(page.chosenBenefits).toEqual([]);
    expect(page.form.controls.amountReceived.enabled).toBe(true);
  });

  it('labels a plan with name, tier, price and length', () => {
    const page = create();
    translate.setTranslation('en', {
      matrimonyOps: {
        subscriptionPlans: { tiers: { GOLD: 'Gold' } },
        activations: { planOption: '{{name}} - {{currency}} {{price}} / {{days}}d' },
      },
    });
    translate.use('en');
    expect(page.planLabel(PLAN('p1'))).toBe('Plan p1 (Gold) - INR 900.00 / 90d');
    expect(page.planLabel({ ...PLAN('p1'), name: 'Gold' })).toBe('Gold - INR 900.00 / 90d');
    expect(page.planLabel({ ...PLAN('p1'), tier: null })).toBe('Plan p1 - INR 900.00 / 90d');
  });

  it('submits the activation, toasts and reloads the queue', () => {
    const page = create();
    page.select(CUSTOMER);
    page.form.patchValue({ paymentReference: 'UTR123' });
    page.submit();
    expect(api.post).toHaveBeenCalledWith('/ops/customers/u1/activate', {
      paymentReference: 'UTR123',
      amountReceived: { code: 'INR', value: 500 },
      planId: null,
    });
    expect(toast.success).toHaveBeenCalled();
    expect(page.selected).toBeNull();
    expect(page.activating).toBe(false);
    expect(api.get).toHaveBeenCalledTimes(3 + 0);
  });

  it('sends the chosen plan id', () => {
    const page = create();
    page.select(CUSTOMER);
    page.form.patchValue({ paymentReference: 'UTR', planId: 'p1' });
    page.onPlanChange();
    page.submit();
    expect(api.post).toHaveBeenCalledWith('/ops/customers/u1/activate', { paymentReference: 'UTR', amountReceived: { code: 'INR', value: 900 }, planId: 'p1' });
  });

  it('shows the server message, or a translated fallback, when activation fails', () => {
    const page = create();
    page.select(CUSTOMER);
    page.form.patchValue({ paymentReference: 'UTR' });
    api.post.mockReturnValueOnce(throwError(() => ({ error: { message: 'Already active' } })));
    page.submit();
    expect(page.errorMessage).toBe('Already active');
    expect(page.activating).toBe(false);
    expect(page.selected).toBe(CUSTOMER);
    api.post.mockReturnValueOnce(throwError(() => ({})));
    page.submit();
    expect(page.errorMessage).toBe(ACTIVATION_I18N.activateFailed);
  });

  it('requires a payment reference', () => {
    const page = create();
    page.select(CUSTOMER);
    page.submit();
    expect(api.post).not.toHaveBeenCalled();
    expect(page.form.controls.paymentReference.touched).toBe(true);
  });

  it('does not submit without the privilege, a selection, or while activating', () => {
    const page = create();
    page.submit();
    page.select(CUSTOMER);
    page.form.patchValue({ paymentReference: 'UTR' });
    page.activating = true;
    page.submit();
    page.activating = false;
    privileges.granted = new Set();
    expect(page.canActivate).toBe(false);
    page.submit();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('cancel clears the selection', () => {
    const page = create();
    page.select(CUSTOMER);
    page.errorMessage = 'x';
    page.cancel();
    expect(page.selected).toBeNull();
    expect(page.errorMessage).toBeNull();
  });

  it('drops a selected customer who has left the queue after a reload', () => {
    const page = create();
    page.select({ ...CUSTOMER, userId: 'gone' });
    page.load();
    expect(page.selected).toBeNull();
    page.select(CUSTOMER);
    page.load();
    expect(page.selected).toBe(CUSTOMER);
  });

  it('rebuilds the table columns when the language changes', () => {
    const page = create();
    const before = page.columns;
    translate.setTranslation('en', { matrimonyOps: { activations: { columns: { customer: 'Customer' } } } });
    expect(page.columns).not.toBe(before);
    expect(page.columns[0].label).toBe('Customer');
  });
});

describe('pending customer columns', () => {
  const t = (key: string) => `t:${key}`;
  const columns = buildPendingCustomerColumns(t);

  it('shows name and email, or a placeholder when the customer has no profile', () => {
    expect(columns[0].render!(CUSTOMER)).toBe('Asha · asha@x.com');
    expect(columns[0].render!({ ...CUSTOMER, fullName: null })).toBe(`t:${ACTIVATION_I18N.noProfile} · asha@x.com`);
  });

  it('shows phone and registration date', () => {
    expect(columns[1].render!(CUSTOMER)).toBe('+911234567890');
    expect(columns[1].render!({ ...CUSTOMER, phoneNumber: null })).toBe('—');
    expect(columns[2].render!(CUSTOMER)).toBe('Jan 5, 2026');
  });

  it('names how the customer registered, a dash when it is not known, and the raw code for an unknown source', () => {
    expect(columns[3].render!({ ...CUSTOMER, registrationSource: 'SELF' })).toBe('t:matrimonyOps.activations.source.SELF');
    expect(columns[3].render!({ ...CUSTOMER, registrationSource: 'AGENT' })).toBe('t:matrimonyOps.activations.source.AGENT');
    expect(columns[3].render!(CUSTOMER)).toBe('—');
    expect(columns[3].render!({ ...CUSTOMER, registrationSource: 'WALKIN' as never })).toBe('WALKIN');
  });
});
