import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { catchError, of } from 'rxjs';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService, rouAmountCode, rouAmountOrNull, rouAmountValue } from 'rou-shared-lib';
import { environment } from '../../environments/environment';

import { TABLE_PAGE_SIZE_OPTIONS } from '../shared/constants/table-cell.constants';
import {
  ApiErrorEnvelope,
  CustomerActivationResponse,
  Page,
  PendingCustomer,
  RegistrationSource,
  SubscriptionPlan,
} from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { ToastService } from '../shared/services/toast-service';
import { amountTextParams } from '../shared/utils/table-cells';
import { translationChanges } from '../shared/utils/translation-changes';
import { PlanBenefitLine, planBenefitLines } from '../subscription-plans/subscription-plans.helpers';
import {
  ACTIVATION_I18N,
  ACTIVATION_PAYMENT_REFERENCE_MAX_LENGTH,
  ACTIVATION_PLANS_PAGE_SIZE,
  buildPendingCustomerColumns,
  REGISTRATION_SOURCE_FILTERS,
  REGISTRATION_SOURCE_KEYS,
  SOURCE_QUERY_PARAM,
} from './activations.constants';

/**
 * Offline-payment activation queue: a customer registers, pays outside the app, Ops confirms
 * the payment here and activates them.
 */
@Component({
  selector: 'app-activations',
  standalone: false,
  templateUrl: './activations.html',
  styleUrl: './activations.scss',
})
export class Activations implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  readonly emptyMessageKey = ACTIVATION_I18N.emptyMessage;
  columns = this.buildColumns();
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;
  readonly sourceFilters = REGISTRATION_SOURCE_FILTERS;
  readonly sourceKeys = REGISTRATION_SOURCE_KEYS;

  /** The chip chosen above the queue; `null` shows everyone. */
  sourceFilter: RegistrationSource | null = null;

  customers: PendingCustomer[] = [];
  loading = false;

  page = 0;
  size = 10;
  hasMore = false;
  totalItems = 0;

  selected: PendingCustomer | null = null;
  activating = false;
  errorMessage: string | null = null;

  readonly form = this.fb.group({
    paymentReference: ['', [Validators.required, Validators.maxLength(ACTIVATION_PAYMENT_REFERENCE_MAX_LENGTH)]],
    amountReceived: [null as number | null],
    planId: [''],
  });

  /** The plans Ops can activate a customer on (Silver, Gold, ...); empty when the plans cannot be read, which leaves the manual amount. */
  plans: SubscriptionPlan[] = [];

  constructor(
    private readonly api: ApiService,
    private readonly toast: ToastService,
  ) {
    translationChanges(this.translate)
      .pipe(takeUntilDestroyed())
      .subscribe(() => (this.columns = this.buildColumns()));
  }

  ngOnInit(): void {
    this.load();
    this.loadPlans();
  }

  private loadPlans(): void {
    this.api
      .get<Page<SubscriptionPlan>>('/ops/subscription-plans', { page: 0, size: ACTIVATION_PLANS_PAGE_SIZE })
      .pipe(catchError(() => of(null)))
      .subscribe((result) => (this.plans = (result?.content ?? []).filter((plan) => plan.active)));
  }

  /** The plan picked on the form, if any. */
  /** The option text of a plan: name, tier, price and length. */
  planLabel(plan: SubscriptionPlan): string {
    const tier = plan.tier ? (this.translate.instant(`matrimonyOps.subscriptionPlans.tiers.${plan.tier}`) as string) : '';
    const price = amountTextParams(plan.price);
    return this.translate.instant('matrimonyOps.activations.planOption', {
      name: tier && tier !== plan.name ? `${plan.name} (${tier})` : plan.name,
      currency: price.currency, price: price.amount, days: plan.durationDays,
    }) as string;
  }

  /** What the chosen plan includes, so Ops can tell the customer what they are paying for. */
  get chosenBenefits(): PlanBenefitLine[] {
    const plan = this.chosenPlan;
    return plan ? planBenefitLines(plan).filter((line) => line.included) : [];
  }

  get chosenPlan(): SubscriptionPlan | null {
    return this.plans.find((plan) => plan.id === this.form.controls.planId.value) ?? null;
  }

  /** Picking a plan fixes the amount to its price (the server settles at that price whatever is sent). */
  onPlanChange(): void {
    const plan = this.chosenPlan;
    if (plan) {
      this.form.controls.amountReceived.setValue(rouAmountValue(plan.price));
      this.form.controls.amountReceived.disable();
    } else {
      this.form.controls.amountReceived.enable();
    }
  }

  /** The currency of the selected customer's fee (what the amount received is entered in); the deployment's default otherwise. */
  get selectedCurrency(): string {
    const customer = this.selected;
    return rouAmountCode(customer?.onboardingFeeAmount, rouAmountCode(customer?.collectedAmount, environment.defaultCurrency));
  }

  /** True when the customer has a configured onboarding fee above zero. */
  hasOnboardingFee(customer: PendingCustomer): boolean {
    return (rouAmountValue(customer.onboardingFeeAmount) ?? 0) > 0;
  }

  load(): void {
    this.loading = true;
    this.api
      .get<Page<PendingCustomer>>('/ops/customers/pending-activation', {
        page: this.page,
        size: this.size,
        ...(this.sourceFilter ? { [SOURCE_QUERY_PARAM]: this.sourceFilter } : {}),
      })
      .subscribe({
        next: (result) => {
          this.customers = result.content;
          this.hasMore = !result.last;
          this.totalItems = result.totalElements;
          this.loading = false;
          if (this.selected && !this.customers.some((c) => c.userId === this.selected?.userId)) {
            this.selected = null;
          }
        },
        error: () => {
          this.loading = false;
        },
      });
  }

  private buildColumns() {
    return buildPendingCustomerColumns((key) => this.translate.instant(key));
  }

  /** Narrows the queue to one source (or back to everyone) and starts from the first page. */
  filterBySource(source: RegistrationSource | null): void {
    if (this.sourceFilter === source) return;
    this.sourceFilter = source;
    this.page = 0;
    this.load();
  }

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  changeSize(size: number): void {
    this.size = size;
    this.page = 0;
    this.load();
  }

  get canActivate(): boolean {
    return this.access.can('MATRIMONY_CUSTOMER_ACTIVATE');
  }

  select(customer: PendingCustomer): void {
    this.selected = customer;
    this.errorMessage = null;
    this.form.reset({
      paymentReference: '',
      amountReceived: rouAmountValue(customer.collectedAmount) ?? (this.hasOnboardingFee(customer) ? rouAmountValue(customer.onboardingFeeAmount) : null),
      planId: '',
    });
    this.form.controls.amountReceived.enable();
  }

  cancel(): void {
    this.selected = null;
    this.errorMessage = null;
  }

  submit(): void {
    if (!this.selected || this.activating || !this.canActivate) return;
    if (this.form.controls.paymentReference.invalid) {
      this.form.controls.paymentReference.markAsTouched();
      return;
    }

    const value = this.form.getRawValue();
    const customer = this.selected;
    this.activating = true;
    this.errorMessage = null;
    this.api
      .post<CustomerActivationResponse>(`/ops/customers/${customer.userId}/activate`, {
        paymentReference: value.paymentReference,
        amountReceived: value.amountReceived
          ? rouAmountOrNull(value.amountReceived, this.chosenPlan ? rouAmountCode(this.chosenPlan.price, this.selectedCurrency) : this.selectedCurrency)
          : null,
        planId: value.planId || null,
      })
      .subscribe({
        next: () => {
          this.activating = false;
          this.selected = null;
          this.toast.success(
            this.translate.instant(ACTIVATION_I18N.activated, { name: customer.fullName ?? customer.email }),
          );
          this.load();
        },
        error: (err: HttpErrorResponse) => {
          this.activating = false;
          const body = err.error as ApiErrorEnvelope | undefined;
          this.errorMessage = body?.message ?? this.translate.instant(ACTIVATION_I18N.activateFailed);
        },
      });
  }
}
