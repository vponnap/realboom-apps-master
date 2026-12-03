import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';

import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouOnboardingAnswers, RouOnboardingForm, RouOnboardingStep, RouPrivilegeAccessService, rouAmountValue } from 'rou-shared-lib';
import { Subject, takeUntil } from 'rxjs';

import { AgentCustomer, ApiErrorEnvelope, OnboardingFee, OnboardingPlanOption } from '../../shared/models/models';
import { OnboardingSchemaEmptyError } from '../../shared/services/onboarding-schema-service';
import { ToastService } from '../../shared/services/toast-service';
import { amountTextParams, cellAmount } from '../../shared/utils/table-cells';
import {
  ADD_CUSTOMER_ADDED_TOAST_KEY,
  ADD_CUSTOMER_CONFIG_CATEGORY_BY_FIELD,
  ADD_CUSTOMER_DEPENDS_ON,
  ADD_CUSTOMER_SEARCHABLE_FIELDS,
  ADD_CUSTOMER_CODE_ERROR_KEYS, ADD_CUSTOMER_ERROR_KEYS,
  ADD_CUSTOMER_FIELD_KEYS,
  ADD_CUSTOMER_GEO_FIELDS,
  ADD_CUSTOMER_NO_HIDDEN_FIELDS,
  ADD_CUSTOMER_OPTION_LABEL_NAMESPACES,
  ADD_CUSTOMER_PAYMENT_DETAIL_KEYS,
  ADD_CUSTOMER_PAYMENT_STEP_KEY,
  addCustomerDateLimits,
} from './add-customer.constants';
import { buildAgentCustomerRequest, isConsentMissing, isPaymentModeMissing, isPlanMissing } from './add-customer.mapper';
import { GeoOptions, NO_GEO_OPTIONS, applyFieldLimits, geoSuggestions } from './add-customer.geo';
import { AddCustomerService } from './add-customer.service';

/** Where the onboarding form is: being fetched, drawn, or failed (with a retry). */
export type AddCustomerFormState = 'loading' | 'ready' | 'error';

/**
 * An agent onboarding a customer on their behalf: the account and the profile are created in one
 * call. The form itself is the active `MATRIMONY_AGENT_MEMBER` onboarding schema, drawn by the shared
 * `rou-onboarding-form`; the offline fee step (cash, UPI, bank transfer, cheque, other) comes from the same schema and is
 * shown only when Ops configured an onboarding fee. The customer is verified (the agent vouches for them) but stays
 * awaiting activation until they have paid the team, exactly like someone who registered by themselves.
 */
@Component({
  selector: 'app-add-customer',
  standalone: false,
  templateUrl: './add-customer.html',
  styleUrl: './add-customer.scss',
})
export class AddCustomer implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly service = inject(AddCustomerService);
  private readonly toast = inject(ToastService);
  private readonly destroy$ = new Subject<void>();

  @ViewChild('mainForm') private mainForm?: RouOnboardingForm;
  @ViewChild('paymentForm') private paymentForm?: RouOnboardingForm;

  state: AddCustomerFormState = 'loading';
  /** Why the form could not be loaded, in the user's language. */
  loadError = '';

  /** Every step of the schema except the fee. */
  mainSteps: RouOnboardingStep[] = [];
  /** The fee step, present only when the schema has one and an onboarding fee is configured. */
  paymentSteps: RouOnboardingStep[] = [];
  /** The payment mode and reference stay hidden until the fee is ticked as collected. */
  paymentHidden: readonly string[] = ADD_CUSTOMER_PAYMENT_DETAIL_KEYS;

  /** Dropdown values for the codes of a select (payment modes); an empty list leaves the field as defined. */
  optionOverrides: Record<string, readonly string[]> = {};
  /** Type-ahead suggestions Ops configured in Platform Config, by schema field key; the fields stay free text. */
  suggestions: Record<string, readonly string[]> = {};
  /** Which answer each where-you-live field follows (state follows country, city follows state). */
  readonly dependsOn = ADD_CUSTOMER_DEPENDS_ON;
  /** The fields drawn as searchable drop-downs over the reference lists. */
  readonly searchableFields = ADD_CUSTOMER_SEARCHABLE_FIELDS;
  /** Drop-downs whose list is still being read: shown disabled with a spinner, never as an empty box. */
  loadingFields: readonly string[] = ADD_CUSTOMER_SEARCHABLE_FIELDS;
  /** Drop-downs whose list could not be read: a free-text box with a notice and a retry action. */
  failedFields: readonly string[] = [];
  private pendingOptionReads = 0;
  private configByField: Record<string, readonly string[]> = {};
  private geo: GeoOptions = NO_GEO_OPTIONS;
  private flatSuggestions: Record<string, readonly string[]> = {};
  readonly dateLimits = addCustomerDateLimits(new Date());

  /** What onboarding costs, as configured by Ops, plus the plans and this deployment's onboarding policy. */
  fee: OnboardingFee = { amount: null };
  /** The plan the agent picked; the amount to collect is its price. */
  planId: string | null = null;

  saving = false;
  errorMessage: string | null = null;
  created: AgentCustomer | null = null;

  private paymentStepOfSchema: RouOnboardingStep | null = null;

  ngOnInit(): void {
    this.loadSteps();
    this.loadOptions();
    // A different gated endpoint from the create call: skip it (free onboarding) when not allowed.
    if (this.access.can('MATRIMONY_AGENT_ONBOARDING_FEE_READ')) {
      this.service
        .loadFee()
        .pipe(takeUntil(this.destroy$))
        .subscribe({
          next: (fee) => {
            this.fee = fee;
            // Only the modes this deployment allows are offered (cash first); without a policy the form keeps its own list.
            if (fee.paymentModes?.length) {
              this.optionOverrides = { ...this.optionOverrides, [ADD_CUSTOMER_FIELD_KEYS.paymentMode]: fee.paymentModes };
            }
            this.showPaymentStep();
          },
          error: () => {
            // Treated as a free onboarding; the server decides the real amount either way.
          },
        });
    }
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Fetches the active onboarding form; also what the retry button calls. */
  loadSteps(): void {
    this.state = 'loading';
    this.loadError = '';
    this.service
      .loadSteps()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (steps) => {
          this.mainSteps = applyFieldLimits(steps.filter((step) => step.key !== ADD_CUSTOMER_PAYMENT_STEP_KEY));
          this.paymentStepOfSchema = steps.find((step) => step.key === ADD_CUSTOMER_PAYMENT_STEP_KEY) ?? null;
          this.paymentSteps = [];
          this.showPaymentStep();
          this.state = 'ready';
        },
        error: (err: unknown) => {
          this.loadError = this.translate.instant(
            err instanceof OnboardingSchemaEmptyError ? ADD_CUSTOMER_ERROR_KEYS.schemaEmpty : ADD_CUSTOMER_ERROR_KEYS.schemaLoadFailed,
          );
          this.state = 'error';
        },
      });
  }

  /** Mirrors the gateway: onboarding a customer needs MATRIMONY_AGENT_CUSTOMER_CREATE. */
  get canCreate(): boolean {
    return this.access.can('MATRIMONY_AGENT_CUSTOMER_CREATE');
  }

  /** Whether there is something to collect (a configured fee or plans to choose from), so the payment step applies. */
  get feeApplies(): boolean {
    return this.hasAmountToCollect && this.paymentSteps.length > 0;
  }

  get plans(): readonly OnboardingPlanOption[] {
    return this.fee.plans ?? [];
  }

  get selectedPlan(): OnboardingPlanOption | null {
    return this.plans.find((plan) => plan.id === this.planId) ?? null;
  }

  /** The amount to collect: the chosen plan's price, otherwise the configured onboarding fee. */
  get amountToCollect(): RouAmount | null {
    const plan = this.selectedPlan;
    return plan ? plan.price : this.fee.amount;
  }

  /** The {{currency}} and {{amount}} of the "fee recorded" line once the customer is created. */
  feeRecordedParams(customer: AgentCustomer): { currency: string; amount: string } {
    return amountTextParams(customer.feeRecorded);
  }

  /** Whether Ops still confirm the money after the agent adds the customer (default: no, the consent activates them). */
  get approvalRequired(): boolean {
    return this.fee.approvalRequired === true;
  }

  onPlanChange(value: string): void {
    this.planId = value || null;
  }

  planLabel(plan: OnboardingPlanOption): string {
    return `${plan.name} - ${cellAmount(plan.price)}`;
  }

  /** The visible text of a code in a select (gender, marital status, payment mode); other fields show the schema's text. */
  readonly optionLabel = (fieldKey: string, value: string): string => {
    const namespace = ADD_CUSTOMER_OPTION_LABEL_NAMESPACES[fieldKey];
    if (!namespace) return value;
    const key = `${namespace}.${value}`;
    const text = this.translate.instant(key) as string;
    return text === key ? value : text;
  };

  /** Retry of a drop-down whose list could not be read: both reads are asked for again. */
  retryOptions(): void {
    this.loadOptions();
  }

  private loadOptions(): void {
    this.pendingOptionReads = 2;
    this.loadingFields = ADD_CUSTOMER_SEARCHABLE_FIELDS;
    this.failedFields = [];
    this.service
      .loadConfigOptions()
      .pipe(takeUntil(this.destroy$))
      .subscribe((byCategory) => {
        const lists: Record<string, readonly string[]> = {};
        for (const [fieldKey, category] of Object.entries(ADD_CUSTOMER_CONFIG_CATEGORY_BY_FIELD)) {
          if (byCategory[category]?.length) lists[fieldKey] = byCategory[category];
        }
        this.configByField = lists;
        this.flatSuggestions = lists;
        this.suggestions = { ...lists, ...this.suggestions };
        this.optionsRead();
      });
    this.service
      .loadGeoOptions()
      .pipe(takeUntil(this.destroy$))
      .subscribe((geo) => {
        this.geo = geo;
        this.onMainAnswers(this.mainForm?.answers ?? {});
        this.optionsRead();
      });
  }

  /** One of the two reference-list reads has finished; when both have, the drop-downs leave their loading state. */
  private optionsRead(): void {
    this.pendingOptionReads = Math.max(0, this.pendingOptionReads - 1);
    if (this.pendingOptionReads > 0) return;
    this.loadingFields = [];
    const geoFields: readonly string[] = [ADD_CUSTOMER_GEO_FIELDS.state, ADD_CUSTOMER_GEO_FIELDS.city];
    this.failedFields = ADD_CUSTOMER_SEARCHABLE_FIELDS.filter((key) =>
      geoFields.includes(key)
        ? this.geo.states.length === 0 && this.geo.cities.length === 0
        : !this.configByField[key]?.length,
    );
  }

  /** Keeps the state and city suggestions in step with the country and state answered so far. */
  onMainAnswers(answers: RouOnboardingAnswers): void {
    const next = { ...this.flatSuggestions, ...geoSuggestions(answers, this.geo) };
    // Every keystroke reports the answers; only redraw the suggestion lists when they actually changed.
    if (JSON.stringify(next) !== JSON.stringify(this.suggestions)) this.suggestions = next;
  }

  onPaymentAnswers(answers: RouOnboardingAnswers): void {
    this.paymentHidden = answers[ADD_CUSTOMER_FIELD_KEYS.feeCollected] === true ? this.alwaysHidden() : ADD_CUSTOMER_PAYMENT_DETAIL_KEYS;
  }

  submit(): void {
    if (!this.canCreate || this.saving || !this.mainForm) {
      return;
    }
    this.mainForm.markAllTouched();
    this.paymentForm?.markAllTouched();
    if (!this.mainForm.valid || (this.paymentForm && !this.paymentForm.valid)) {
      return;
    }

    const answers: RouOnboardingAnswers = { ...this.mainForm.answers, ...(this.feeApplies ? this.paymentForm?.answers : {}) };
    if (isPaymentModeMissing(answers, this.feeApplies)) {
      this.errorMessage = this.translate.instant(ADD_CUSTOMER_ERROR_KEYS.choosePaymentMode);
      return;
    }
    if (isPlanMissing(answers, this.feeApplies, this.fee.planRequired === true, this.planId)) {
      this.errorMessage = this.translate.instant(ADD_CUSTOMER_ERROR_KEYS.choosePlan);
      return;
    }
    if (isConsentMissing(answers, this.feeApplies, this.fee.consentRequired !== false)) {
      this.errorMessage = this.translate.instant(ADD_CUSTOMER_ERROR_KEYS.chooseConsent);
      return;
    }

    this.saving = true;
    this.errorMessage = null;
    this.service
      .create(buildAgentCustomerRequest(answers, this.feeApplies, this.planId))
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (customer) => {
          this.saving = false;
          this.created = customer;
          this.toast.success(this.translate.instant(ADD_CUSTOMER_ADDED_TOAST_KEY));
        },
        error: (err: HttpErrorResponse) => {
          this.saving = false;
          const body = err.error as ApiErrorEnvelope | undefined;
          const fieldErrors = body?.fieldErrors ? Object.values(body.fieldErrors).join(' ') : '';
          const codeKey = body?.errorCode ? ADD_CUSTOMER_CODE_ERROR_KEYS[body.errorCode] : undefined;
          this.errorMessage = codeKey
            ? this.translate.instant(codeKey)
            : [body?.message, fieldErrors].filter(Boolean).join(' ') || this.translate.instant(ADD_CUSTOMER_ERROR_KEYS.addFailed);
        },
      });
  }

  addAnother(): void {
    this.created = null;
    this.planId = null;
    this.paymentHidden = ADD_CUSTOMER_PAYMENT_DETAIL_KEYS;
  }

  private get hasAmountToCollect(): boolean {
    return (rouAmountValue(this.fee.amount) ?? 0) > 0 || this.plans.length > 0;
  }

  /** Fields that stay hidden even once the fee is ticked: the consent, when this deployment does not ask for it. */
  private alwaysHidden(): readonly string[] {
    return this.fee.consentRequired === false ? [ADD_CUSTOMER_FIELD_KEYS.consentCollected] : ADD_CUSTOMER_NO_HIDDEN_FIELDS;
  }

  /** The fee step is drawn only once both the form and the fee or plans are known, and only when something is to be collected. */
  private showPaymentStep(): void {
    if (this.paymentSteps.length === 0 && this.paymentStepOfSchema && this.hasAmountToCollect) {
      this.paymentSteps = [this.paymentStepOfSchema];
    }
  }
}
