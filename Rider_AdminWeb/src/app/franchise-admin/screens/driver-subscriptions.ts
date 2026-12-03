import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { NotificationService } from '../../shared/services/notification-service';
import {
  BLOCKED_REASON_LABEL_KEYS, CASHBACK_STATUS_LABEL_KEYS, CASHBACK_STATUS_TONES, CHARGE_STATUS_LABEL_KEYS, CHARGE_STATUS_TONES, DEFAULT_CASHBACK_PERCENT,
  DEFAULT_PLAN_PERIOD, DEFAULT_PLAN_PRICE, DRIVER_SUBSCRIPTION_PRIVILEGES, DRIVER_SUBSCRIPTION_STATUSES, DRIVER_SUBSCRIPTION_STATUS_LABEL_KEYS,
  DRIVER_SUBSCRIPTION_STATUS_TONES, EMPTY_SUBSCRIPTION_FILTER, MAX_CASHBACK_PERCENT, MAX_DRIVER_USER_ID, MAX_SUBSCRIPTION_PLAN_NAME, SUBSCRIPTION_PERIODS,
  SUBSCRIPTION_PERIOD_LABEL_KEYS,
} from '../driver-subscriptions.constants';
import { PlanFormValue, periodOrderValidator, planCreateRequest, planFormValue, planUpdateRequest, positiveAmountValidator } from '../driver-subscriptions.helpers';
import {
  DriverSubscription, DriverSubscriptionCharge, DriverSubscriptionPlan, DriverSubscriptionStatus, DriverSubscriptionTab, SubscriptionPeriod,
} from '../driver-subscriptions.models';
import { DriverSubscriptionsService } from '../driver-subscriptions.service';
import { CURRENCY_PATTERN, DAY_PATTERN, DEFAULT_CURRENCY, DEFAULT_PAGE_SIZE, MONEY_PATTERN } from '../franchise-admin.constants';
import { labelKey } from '../franchise-admin.helpers';
import { FranchiseErrorService } from '../franchise-admin.service';

/**
 * Driver subscriptions (`franchise.driver_subscriptions`): the organization's subscription plans (for the whole organization or one
 * franchise: period, price and next-day cashback) with add and change, and the drivers' subscriptions with each period's charge and
 * cashback. Plans are managed by organization administrators only. Each tab and action shows only with its privilege.
 */
@Component({
  selector: 'app-driver-subscriptions',
  standalone: false,
  templateUrl: './driver-subscriptions.html',
  styleUrl: './franchise-screen.scss',
})
export class DriverSubscriptionsScreen implements OnInit {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(DriverSubscriptionsService);
  private readonly errors = inject(FranchiseErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroyRef = inject(DestroyRef);

  readonly privileges = DRIVER_SUBSCRIPTION_PRIVILEGES;
  readonly periods = SUBSCRIPTION_PERIODS;
  readonly statuses = DRIVER_SUBSCRIPTION_STATUSES;
  readonly periodKeys = SUBSCRIPTION_PERIOD_LABEL_KEYS;
  readonly statusKeys = DRIVER_SUBSCRIPTION_STATUS_LABEL_KEYS;
  readonly statusTones = DRIVER_SUBSCRIPTION_STATUS_TONES;
  readonly reasonKeys = BLOCKED_REASON_LABEL_KEYS;
  readonly chargeKeys = CHARGE_STATUS_LABEL_KEYS;
  readonly chargeTones = CHARGE_STATUS_TONES;
  readonly cashbackKeys = CASHBACK_STATUS_LABEL_KEYS;
  readonly cashbackTones = CASHBACK_STATUS_TONES;
  readonly nameMax = MAX_SUBSCRIPTION_PLAN_NAME;
  readonly cashbackMax = MAX_CASHBACK_PERCENT;

  /** What the person may see; decided once, as the tabs are built. */
  readonly canPlans = this.access.can(DRIVER_SUBSCRIPTION_PRIVILEGES.planList);
  readonly canSubscriptions = this.access.can(DRIVER_SUBSCRIPTION_PRIVILEGES.subscriptionList);
  readonly tab = signal<DriverSubscriptionTab>(this.canPlans || !this.canSubscriptions ? 'plans' : 'subscriptions');

  // --- plans ---
  readonly planFilter = this.fb.group({ franchiseId: this.fb.control(''), includeInactive: this.fb.control(false) });
  readonly plans = signal<DriverSubscriptionPlan[]>([]);
  readonly plansLoading = signal(false);
  readonly plansError = signal('');
  readonly hasPlans = computed(() => this.plans().length > 0);
  /** The plan form: open for a new plan ({@code editing} null) or for a change. */
  readonly formOpen = signal(false);
  readonly editing = signal<DriverSubscriptionPlan | null>(null);
  readonly saving = signal(false);
  readonly planForm = this.fb.group({
    franchiseId: this.fb.control(''),
    name: this.fb.control('', [Validators.required, Validators.maxLength(MAX_SUBSCRIPTION_PLAN_NAME)]),
    period: this.fb.control<SubscriptionPeriod>(DEFAULT_PLAN_PERIOD, Validators.required),
    price: this.fb.control(DEFAULT_PLAN_PRICE, [Validators.required, Validators.pattern(MONEY_PATTERN), positiveAmountValidator]),
    currency: this.fb.control(DEFAULT_CURRENCY, [Validators.required, Validators.pattern(CURRENCY_PATTERN)]),
    cashbackPercent: this.fb.control(DEFAULT_CASHBACK_PERCENT, [Validators.required, Validators.min(0), Validators.max(MAX_CASHBACK_PERCENT)]),
    active: this.fb.control(true),
    effectiveFrom: this.fb.control('', Validators.pattern(DAY_PATTERN)),
    effectiveTo: this.fb.control('', Validators.pattern(DAY_PATTERN)),
  }, { validators: periodOrderValidator });

  // --- subscriptions ---
  readonly subscriptionFilter = this.fb.group({
    status: this.fb.control<DriverSubscriptionStatus | ''>(EMPTY_SUBSCRIPTION_FILTER.status),
    franchiseId: this.fb.control(EMPTY_SUBSCRIPTION_FILTER.franchiseId),
    driverUserId: this.fb.control(EMPTY_SUBSCRIPTION_FILTER.driverUserId, Validators.maxLength(MAX_DRIVER_USER_ID)),
  });
  readonly subscriptions = signal<DriverSubscription[]>([]);
  readonly subscriptionsTotal = signal(0);
  readonly subscriptionsPage = signal(1);
  readonly subscriptionsPageSize = signal(DEFAULT_PAGE_SIZE);
  readonly subscriptionsLoading = signal(false);
  readonly subscriptionsError = signal('');
  readonly hasSubscriptions = computed(() => this.subscriptions().length > 0);
  private subscriptionsLoaded = false;

  // --- charges of one subscription ---
  readonly selected = signal<DriverSubscription | null>(null);
  readonly charges = signal<DriverSubscriptionCharge[]>([]);
  readonly chargesTotal = signal(0);
  readonly chargesPage = signal(1);
  readonly chargesPageSize = signal(DEFAULT_PAGE_SIZE);
  readonly chargesLoading = signal(false);
  readonly chargesError = signal('');

  ngOnInit(): void {
    if (this.tab() === 'plans' && this.canPlans) {
      this.loadPlans();
    } else if (this.tab() === 'subscriptions') {
      this.loadSubscriptions();
    }
  }

  selectTab(tab: DriverSubscriptionTab): void {
    this.tab.set(tab);
    if (tab === 'subscriptions' && !this.subscriptionsLoaded) {
      this.loadSubscriptions();
    } else if (tab === 'plans' && this.plans().length === 0 && !this.plansLoading()) {
      this.loadPlans();
    }
  }

  enumLabel(map: Readonly<Record<string, string>>, code: string | null | undefined): string {
    const key = labelKey(map, code);
    return key ? this.translate.instant(key) : code ?? '';
  }

  // --- plans ---
  loadPlans(): void {
    this.plansLoading.set(true);
    this.plansError.set('');
    const filter = this.planFilter.getRawValue();
    this.service.listPlans(filter.franchiseId, filter.includeInactive)
      .pipe(finalize(() => this.plansLoading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (plans) => this.plans.set(plans ?? []),
        error: (err: unknown) => {
          this.plans.set([]);
          this.plansError.set(this.errors.messageFor(err, 'adminFranchise.driverSubscriptions.plans.loadError'));
        },
      });
  }

  resetPlanFilter(): void {
    this.planFilter.reset({ franchiseId: '', includeInactive: false });
    this.loadPlans();
  }

  openCreate(): void {
    this.editing.set(null);
    this.planForm.reset({
      franchiseId: '', name: '', period: DEFAULT_PLAN_PERIOD, price: DEFAULT_PLAN_PRICE, currency: DEFAULT_CURRENCY,
      cashbackPercent: DEFAULT_CASHBACK_PERCENT, active: true, effectiveFrom: '', effectiveTo: '',
    });
    this.planForm.controls.franchiseId.enable();
    this.planForm.controls.period.enable();
    this.formOpen.set(true);
  }

  openEdit(plan: DriverSubscriptionPlan): void {
    this.editing.set(plan);
    this.planForm.reset(planFormValue(plan, DEFAULT_CURRENCY));
    // the period and the franchise of a plan cannot change
    this.planForm.controls.franchiseId.disable();
    this.planForm.controls.period.disable();
    this.formOpen.set(true);
  }

  closeForm(): void {
    if (!this.saving()) {
      this.formOpen.set(false);
      this.editing.set(null);
    }
  }

  /** True when the control was touched and is not valid, so the template shows its message. */
  invalid(name: keyof PlanFormValue): boolean {
    const control = this.planForm.controls[name];
    return control.invalid && (control.touched || control.dirty);
  }

  savePlan(): void {
    if (this.saving()) {
      return;
    }
    if (this.planForm.invalid) {
      this.planForm.markAllAsTouched();
      return;
    }
    const value: PlanFormValue = this.planForm.getRawValue();
    const plan = this.editing();
    const call: Observable<DriverSubscriptionPlan> = plan
      ? this.service.updatePlan(plan.id, planUpdateRequest(plan, value))
      : this.service.createPlan(planCreateRequest(value));
    this.saving.set(true);
    call.pipe(finalize(() => this.saving.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notifier.success(this.translate.instant(plan ? 'adminFranchise.driverSubscriptions.plans.updated' : 'adminFranchise.driverSubscriptions.plans.created'));
        this.formOpen.set(false);
        this.editing.set(null);
        this.loadPlans();
      },
      error: (err: unknown) => {
        if (this.errors.isStale(err)) {
          this.notifier.error(this.translate.instant('adminFranchise.common.staleReload'));
          this.formOpen.set(false);
          this.editing.set(null);
          this.loadPlans();
          return;
        }
        this.notifier.error(this.errors.messageFor(err, 'adminFranchise.driverSubscriptions.plans.saveError'));
      },
    });
  }

  // --- subscriptions ---
  loadSubscriptions(): void {
    this.subscriptionsLoaded = true;
    this.subscriptionsLoading.set(true);
    this.subscriptionsError.set('');
    this.service.listSubscriptions(this.subscriptionFilter.getRawValue(), this.subscriptionsPage() - 1, this.subscriptionsPageSize())
      .pipe(finalize(() => this.subscriptionsLoading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.subscriptions.set(result?.items ?? []);
          this.subscriptionsTotal.set(result?.total ?? 0);
        },
        error: (err: unknown) => {
          this.subscriptions.set([]);
          this.subscriptionsTotal.set(0);
          this.subscriptionsError.set(this.errors.messageFor(err, 'adminFranchise.driverSubscriptions.subscriptions.loadError'));
        },
      });
  }

  applySubscriptionFilter(): void {
    if (this.subscriptionFilter.invalid) {
      return;
    }
    this.subscriptionsPage.set(1);
    this.loadSubscriptions();
  }

  resetSubscriptionFilter(): void {
    this.subscriptionFilter.reset({ ...EMPTY_SUBSCRIPTION_FILTER });
    this.applySubscriptionFilter();
  }

  goToSubscriptionsPage(page: number): void {
    this.subscriptionsPage.set(page);
    this.loadSubscriptions();
  }

  changeSubscriptionsPageSize(size: number): void {
    this.subscriptionsPageSize.set(size);
    this.subscriptionsPage.set(1);
    this.loadSubscriptions();
  }

  // --- charges ---
  openCharges(subscription: DriverSubscription): void {
    this.selected.set(subscription);
    this.chargesPage.set(1);
    this.charges.set([]);
    this.chargesTotal.set(0);
    this.loadCharges();
  }

  closeCharges(): void {
    this.selected.set(null);
    this.charges.set([]);
    this.chargesError.set('');
  }

  loadCharges(): void {
    const subscription = this.selected();
    if (!subscription) {
      return;
    }
    this.chargesLoading.set(true);
    this.chargesError.set('');
    this.service.listCharges(subscription.id, this.chargesPage() - 1, this.chargesPageSize())
      .pipe(finalize(() => this.chargesLoading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.charges.set(result?.items ?? []);
          this.chargesTotal.set(result?.total ?? 0);
        },
        error: (err: unknown) => {
          this.charges.set([]);
          this.chargesTotal.set(0);
          this.chargesError.set(this.errors.messageFor(err, 'adminFranchise.driverSubscriptions.charges.loadError'));
        },
      });
  }

  goToChargesPage(page: number): void {
    this.chargesPage.set(page);
    this.loadCharges();
  }

  changeChargesPageSize(size: number): void {
    this.chargesPageSize.set(size);
    this.chargesPage.set(1);
    this.loadCharges();
  }
}
