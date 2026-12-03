import { ScreenHelp } from '../../shared/components/screen-help/screen-help';
import { ChangeDetectorRef } from '@angular/core';
import { TestBed, ComponentFixture } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouOnboardingForm, RouOnboardingStep, RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { OnboardingSchemaEmptyError } from '../../shared/services/onboarding-schema-service';
import { ToastService } from '../../shared/services/toast-service';
import { AddCustomer } from './add-customer';
import { ADD_CUSTOMER_ERROR_KEYS, ADD_CUSTOMER_SEARCHABLE_FIELDS } from './add-customer.constants';
import { AddCustomerService } from './add-customer.service';

const STEPS: RouOnboardingStep[] = [
  {
    key: 'account',
    title: 'Account',
    fields: [
      { key: 'email', label: 'Email', type: 'EMAIL', required: true },
      { key: 'mobile', label: 'Mobile', type: 'PHONE', required: true },
    ],
  },
  {
    key: 'basic',
    title: 'Basic',
    fields: [
      { key: 'fullName', label: 'Full name', type: 'TEXT', required: true },
      { key: 'gender', label: 'Gender', type: 'SELECT', required: true, options: ['MALE', 'FEMALE'] },
      { key: 'community', label: 'Community', type: 'TEXT' },
      { key: 'annualIncome', label: 'Annual income', type: 'NUMBER', minValue: 0 },
    ],
  },
  {
    key: 'payment',
    title: 'Payment',
    fields: [
      { key: 'feeCollected', label: 'Fee collected', type: 'CHECKBOX' },
      { key: 'paymentMode', label: 'Received by', type: 'SELECT', options: ['CASH', 'UPI', 'BANK_TRANSFER', 'CHEQUE', 'OTHER'] },
      { key: 'paymentReference', label: 'Reference', type: 'TEXT' },
      { key: 'consentCollected', label: 'I collected this amount', type: 'CHECKBOX' },
    ],
  },
];

describe('AddCustomer (schema driven)', () => {
  let service: {
    loadSteps: ReturnType<typeof vi.fn>;
    loadConfigOptions: ReturnType<typeof vi.fn>;
    loadGeoOptions: ReturnType<typeof vi.fn>;
    loadFee: ReturnType<typeof vi.fn>;
    create: ReturnType<typeof vi.fn>;
  };
  let fixture: ComponentFixture<AddCustomer>;

  function forms(): RouOnboardingForm[] {
    return fixture.debugElement.queryAll(By.directive(RouOnboardingForm)).map((el) => el.componentInstance as RouOnboardingForm);
  }

  async function create(): Promise<AddCustomer> {
    TestBed.configureTestingModule({
      declarations: [AddCustomer, ScreenHelp],
      imports: [TranslateModule.forRoot(), FormsModule, ReactiveFormsModule, RouSharedLibModule],
      providers: [
        provideRouter([]),
        { provide: AddCustomerService, useValue: service },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
        {
          provide: RouPrivilegeAccessService,
          useValue: { can: () => true, changes$: of() },
        },
      ],
    });
    fixture = TestBed.createComponent(AddCustomer);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  function fillRequired(main: RouOnboardingForm): void {
    main.form.controls['email'].setValue('asha@example.com');
    main.form.controls['mobile'].setValue('+919876543210');
    main.form.controls['fullName'].setValue('Asha');
    main.form.controls['gender'].setValue('FEMALE');
  }

  beforeEach(() => {
    service = {
      loadSteps: vi.fn().mockReturnValue(of(STEPS)),
      loadConfigOptions: vi.fn().mockReturnValue(of({ COMMUNITY: ['Kamma', 'Reddy'], RELIGION: [] })),
      loadGeoOptions: vi.fn().mockReturnValue(of({ states: [], cities: [] })),
      loadFee: vi.fn().mockReturnValue(of({ amount: { code: 'INR', value: 500 } })),
      create: vi.fn().mockReturnValue(of({ userId: 'u1', email: 'asha@example.com', profileId: 'p1', accountStatus: 'PENDING_ACTIVATION', feeRecorded: { code: 'INR', value: 500 } })),
    };
  });

  it('draws the schema, with the fee step in its own form and configured options as type-ahead suggestions', async () => {
    const component = await create();
    const [main, payment] = forms();
    expect(component.state).toBe('ready');
    expect(Object.keys(main.form.controls)).toEqual(['email', 'mobile', 'fullName', 'gender', 'community', 'annualIncome']);
    expect(Object.keys(payment.form.controls)).toEqual(['feeCollected', 'paymentMode', 'paymentReference', 'consentCollected']);
    // Community has Ops-configured values: a searchable drop-down over them (the value stays plain text, "Other" allows a value
    // that is not listed).
    expect(main.kind(STEPS[1].fields[2])).toBe('text');
    expect(component.suggestions['community']).toEqual(['Kamma', 'Reddy']);
    expect(component.suggestions['religion']).toBeUndefined();
    expect(component.searchableFields).toContain('community');
    const dropdown = fixture.nativeElement.querySelector('rou-searchable-select #' + main.uid + '-community') as HTMLInputElement;
    expect(dropdown.getAttribute('role')).toBe('combobox');
    dropdown.click();
    fixture.detectChanges();
    const rows = Array.from(document.querySelectorAll('.rou-ss-panel__option')).map((row) => row.textContent?.trim());
    expect(rows).toEqual(['Kamma', 'Reddy', 'Other / not listed']);
  });

  it('shows every drop-down as loading (disabled, spinner) until both reference-list reads finished', async () => {
    const config = new Subject<Record<string, string[]>>();
    service.loadConfigOptions.mockReturnValue(config);
    const component = await create();
    fixture.detectChanges();
    expect(component.loadingFields).toEqual(ADD_CUSTOMER_SEARCHABLE_FIELDS);
    expect(fixture.nativeElement.querySelector('rou-searchable-select .rou-ss__spinner')).toBeTruthy();

    config.next({ COMMUNITY: ['Kamma'] });
    config.complete();
    expect(component.loadingFields).toEqual([]);
    expect(component.failedFields).not.toContain('community');
  });

  it('marks the lists that could not be read as failed (free text, notice, retry) and asks again on retry', async () => {
    service.loadConfigOptions.mockReturnValue(of({}));
    service.loadGeoOptions.mockReturnValue(of({ states: [], cities: [] }));
    const component = await create();
    fixture.detectChanges();

    expect(component.failedFields).toEqual(expect.arrayContaining(['community', 'religion', 'state']));
    expect(fixture.nativeElement.querySelector('rou-searchable-select .rou-ss__notice .rou-ss__link')).toBeTruthy();

    service.loadConfigOptions.mockReturnValue(of({ COMMUNITY: ['Kamma'], RELIGION: ['Hindu'] }));
    component.retryOptions();
    // The test runs without zone.js, which only redraws a view that was marked dirty (the app's click handlers do that).
    fixture.debugElement.injector.get(ChangeDetectorRef).markForCheck();
    fixture.detectChanges();
    expect(service.loadConfigOptions).toHaveBeenCalledTimes(2);
    expect(component.failedFields).not.toContain('community');
    expect(component.failedFields).not.toContain('religion');
  });

  it('leaves the fee step out when no fee is configured', async () => {
    service.loadFee.mockReturnValue(of({ amount: { code: 'INR', value: 0 } }));
    const component = await create();
    expect(forms().length).toBe(1);
    expect(component.feeApplies).toBe(false);
  });

  it('does not submit an invalid form', async () => {
    const component = await create();
    component.submit();
    expect(service.create).not.toHaveBeenCalled();
    expect(forms()[0].valid).toBe(false);
  });

  it('asks for a payment mode when the fee is ticked as collected', async () => {
    const component = await create();
    const [main, payment] = forms();
    fillRequired(main);
    payment.form.controls['feeCollected'].setValue(true);
    component.submit();
    expect(service.create).not.toHaveBeenCalled();
    expect(component.errorMessage).toBe(ADD_CUSTOMER_ERROR_KEYS.choosePaymentMode);
  });

  it('posts the account, profile and offline payment', async () => {
    const component = await create();
    const [main, payment] = forms();
    fillRequired(main);
    main.form.controls['community'].setValue('Kamma');
    main.form.controls['annualIncome'].setValue(1200000);
    payment.form.controls['feeCollected'].setValue(true);
    // Ticking the box reveals the payment details (the page re-binds the hidden fields on the next change detection).
    fixture.detectChanges();
    payment.form.controls['paymentMode'].setValue('CASH');
    payment.form.controls['consentCollected'].setValue(true);
    component.submit();
    expect(service.create).toHaveBeenCalledWith({
      email: 'asha@example.com',
      mobile: '+919876543210',
      profile: { fullName: 'Asha', gender: 'FEMALE', community: 'Kamma', annualIncome: { code: 'INR', value: 1200000 } },
      feeCollected: true,
      paymentMode: 'CASH',
      paymentReference: null,
      planId: null,
      consentCollected: true,
    });
    expect(component.created?.email).toBe('asha@example.com');
    expect(component.feeRecordedParams(component.created!)).toEqual({ currency: 'INR', amount: '500.00' });
  });

  it('asks for the agent consent before adding a customer whose fee was collected', async () => {
    const component = await create();
    const [main, payment] = forms();
    fillRequired(main);
    payment.form.controls['feeCollected'].setValue(true);
    fixture.detectChanges();
    payment.form.controls['paymentMode'].setValue('CASH');
    component.submit();
    expect(service.create).not.toHaveBeenCalled();
    expect(component.errorMessage).toBe(ADD_CUSTOMER_ERROR_KEYS.chooseConsent);
  });

  it('does not ask for consent when the deployment does not require it', async () => {
    service.loadFee.mockReturnValue(of({ amount: { code: 'INR', value: 500 }, consentRequired: false }));
    const component = await create();
    const [main, payment] = forms();
    fillRequired(main);
    payment.form.controls['feeCollected'].setValue(true);
    fixture.detectChanges();
    payment.form.controls['paymentMode'].setValue('CASH');
    component.submit();
    expect(service.create).toHaveBeenCalled();
  });

  it('collects the price of the chosen plan and sends the plan id', async () => {
    service.loadFee.mockReturnValue(
      of({
        amount: { code: 'INR', value: 500 },
        plans: [
          { id: 'plan-silver', name: 'Silver', price: { code: 'INR', value: 1999 }, durationDays: 180 },
          { id: 'plan-gold', name: 'Gold', price: { code: 'INR', value: 4999 }, durationDays: 365 },
        ],
      }),
    );
    const component = await create();
    component.onPlanChange('plan-gold');
    expect(component.amountToCollect).toEqual({ code: 'INR', value: 4999 });
    expect(component.planLabel(component.plans[1])).toBe('Gold - ₹4,999.00');
    component.onPlanChange('');
    expect(component.amountToCollect).toEqual({ code: 'INR', value: 500 });
    component.onPlanChange('plan-gold');
    const [main, payment] = forms();
    fillRequired(main);
    payment.form.controls['feeCollected'].setValue(true);
    fixture.detectChanges();
    payment.form.controls['paymentMode'].setValue('CASH');
    payment.form.controls['consentCollected'].setValue(true);
    component.submit();
    expect(service.create.mock.calls[0][0]).toMatchObject({ planId: 'plan-gold', consentCollected: true });
  });

  it('insists on a plan when the deployment requires one', async () => {
    service.loadFee.mockReturnValue(
      of({ amount: { code: 'INR', value: 0 }, planRequired: true, plans: [{ id: 'p', name: 'Gold', price: { code: 'INR', value: 4999 }, durationDays: 365 }] }),
    );
    const component = await create();
    const [main, payment] = forms();
    fillRequired(main);
    payment.form.controls['feeCollected'].setValue(true);
    fixture.detectChanges();
    payment.form.controls['paymentMode'].setValue('CASH');
    payment.form.controls['consentCollected'].setValue(true);
    component.submit();
    expect(service.create).not.toHaveBeenCalled();
    expect(component.errorMessage).toBe(ADD_CUSTOMER_ERROR_KEYS.choosePlan);
  });

  it('offers only the payment modes the deployment allows', async () => {
    service.loadFee.mockReturnValue(of({ amount: { code: 'INR', value: 500 }, paymentModes: ['CASH'] }));
    const component = await create();
    expect(component.optionOverrides['paymentMode']).toEqual(['CASH']);
  });

  it('shows a clear message and retries when the form cannot be loaded', async () => {
    service.loadSteps.mockReturnValueOnce(throwError(() => new Error('down')));
    const component = await create();
    expect(component.state).toBe('error');
    expect(component.loadError).toBe(ADD_CUSTOMER_ERROR_KEYS.schemaLoadFailed);
    component.loadSteps();
    expect(component.state).toBe('ready');
  });

  it('says so when no form is published', async () => {
    service.loadSteps.mockReturnValue(throwError(() => new OnboardingSchemaEmptyError()));
    const component = await create();
    expect(component.state).toBe('error');
    expect(component.loadError).toBe(ADD_CUSTOMER_ERROR_KEYS.schemaEmpty);
  });

  describe('where you live and the height limit', () => {
    const geo = {
      states: [{ value: 'Karnataka', parent: 'India' }, { value: 'Bagmati', parent: 'Nepal' }],
      cities: [{ value: 'Mysuru', parent: 'Karnataka' }, { value: 'Kathmandu', parent: 'Bagmati' }],
    };

    it('suggests the states of the chosen country and the cities of the chosen state', async () => {
      service.loadGeoOptions.mockReturnValue(of(geo));
      const component = await create();

      expect(component.suggestions['state']).toEqual([]);
      component.onMainAnswers({ country: 'India' });
      expect(component.suggestions['state']).toEqual(['Karnataka']);
      expect(component.suggestions['city']).toEqual([]);
      component.onMainAnswers({ country: 'India', state: 'Karnataka' });
      expect(component.suggestions['city']).toEqual(['Mysuru']);
      expect(component.suggestions['community']).toEqual(['Kamma', 'Reddy']);
    });

    it('does not redraw the suggestions when an answer changed nothing they depend on', async () => {
      service.loadGeoOptions.mockReturnValue(of(geo));
      const component = await create();
      component.onMainAnswers({ country: 'India' });
      const before = component.suggestions;
      component.onMainAnswers({ country: 'India', fullName: 'Asha' });
      expect(component.suggestions).toBe(before);
    });

    it('wires state to follow country and city to follow state', async () => {
      const component = await create();
      expect(component.dependsOn).toEqual({ state: 'country', city: 'state' });
    });
  });
});
