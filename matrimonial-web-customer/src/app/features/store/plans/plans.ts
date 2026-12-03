import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { forkJoin, of } from 'rxjs';
import { catchError, finalize } from 'rxjs/operators';
import { AuthService } from '../../../core/services/auth.service';
import { BrandingService } from '../../../core/services/branding.service';
import { CheckoutResult, CheckoutService } from '../../../core/services/checkout.service';
import { FEATURE_FALLBACK } from '../../../core/constants/self-registration.constants';
import { SelfRegistrationFeatures } from '../../../core/models/self-registration.models';
import { SelfRegistrationConfigService } from '../../../core/services/self-registration-config.service';
import { PlanBenefitLine, daysLeft, formatMoney, planBenefitLines, planLength, pricePerMonth } from '../store.helpers';
import { Plan, PlanHistoryEntry, Subscription } from '../store.models';
import { StoreService } from '../store.service';

/** Where a purchase stands. */
type Purchase =
  | { stage: 'idle' }
  /** The gateway page was opened in another tab: the member says when they are done. */
  | { stage: 'awaiting'; transactionId: string; plan: Plan }
  | { stage: 'confirming' };

/**
 * Membership: the current subscription (with cancel) and the plans on offer. Buying starts a purchase on the server, the
 * gateway leg is finished by CheckoutService, and the server then confirms with the gateway and activates the plan.
 */
@Component({
  selector: 'app-plans',
  templateUrl: './plans.html',
  styleUrl: './plans.scss',
  standalone: false,
})
export class Plans implements OnInit {
  private readonly store = inject(StoreService);
  private readonly checkout = inject(CheckoutService);
  private readonly auth = inject(AuthService);
  private readonly branding = inject(BrandingService).branding;
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly config = inject(SelfRegistrationConfigService);

  readonly money = formatMoney;
  readonly perMonth = pricePerMonth;
  readonly lengthOf = planLength;

  plans: Plan[] = [];
  subscription: Subscription | null = null;
  /** The plans the member has had, with what they used during each (empty when it cannot be read). */
  history: PlanHistoryEntry[] = [];
  loading = true;
  failed = false;
  /** Plan being bought (its button is busy). */
  buyingId: string | null = null;
  purchase: Purchase = { stage: 'idle' };
  cancelling = false;
  /** What the deployment allows: until it answers (or if it cannot) the plans are view-only. */
  features: SelfRegistrationFeatures = { ...FEATURE_FALLBACK };

  ngOnInit(): void {
    this.config.features().subscribe((features) => {
      this.features = features;
      this.cdr.markForCheck();
    });
    this.load();
  }

  /** True when the member may buy or extend a plan here; otherwise staff assign it after the member's payment. */
  get canBuy(): boolean {
    return this.features.selfPurchase;
  }

  get active(): boolean {
    return this.subscription?.status === 'ACTIVE';
  }

  get remainingDays(): number {
    return daysLeft(this.subscription?.expiresAt, new Date());
  }

  load(): void {
    this.loading = true;
    this.failed = false;
    forkJoin({ plans: this.store.plans(), subscription: this.store.mine(), history: this.store.history().pipe(catchError(() => of([] as PlanHistoryEntry[]))) })
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: ({ plans, subscription, history }) => {
          this.plans = plans;
          this.subscription = subscription;
          this.history = history;
        },
        error: () => (this.failed = true),
      });
  }

  buy(plan: Plan): void {
    if (this.buyingId) return;
    this.buyingId = plan.id;
    this.store.purchase(plan.id).subscribe({
      next: (checkout) => {
        void this.finish(checkout.transactionId, plan, this.checkout.run(checkout, plan.name, this.customer(), this.branding.appName));
      },
      error: () => {
        this.buyingId = null;
        this.toast.error(this.translate.instant('customerApp.store.errors.purchase'));
        this.cdr.markForCheck();
      },
    });
  }

  /** The member says they finished the payment in the other tab. */
  confirmAwaiting(): void {
    if (this.purchase.stage === 'awaiting') this.confirm(this.purchase.transactionId);
  }

  abandon(): void {
    this.purchase = { stage: 'idle' };
    this.buyingId = null;
  }

  cancelSubscription(): void {
    this.dialog
      .confirm({
        title: this.translate.instant('customerApp.store.cancelTitle'),
        message: this.translate.instant('customerApp.store.cancelMessage'),
        icon: 'bi-x-circle',
        variant: 'danger',
        confirmText: this.translate.instant('customerApp.store.cancel'),
        cancelText: this.translate.instant('customerApp.store.keep'),
      })
      .subscribe((confirmed) => {
        if (!confirmed) return;
        this.cancelling = true;
        this.store
          .cancel()
          .pipe(finalize(() => { this.cancelling = false; this.cdr.markForCheck(); }))
          .subscribe({
            next: (subscription) => {
              this.subscription = subscription;
              this.toast.success(this.translate.instant('customerApp.store.cancelled'));
            },
            error: () => this.toast.error(this.translate.instant('customerApp.store.errors.cancel')),
          });
      });
  }

  /** What a plan includes, in words. */
  benefitsOf(plan: Plan): PlanBenefitLine[] {
    return planBenefitLines(plan);
  }

  /** True for the plan the member is on right now. */
  isCurrent(plan: Plan): boolean {
    return this.active && this.subscription?.planId === plan.id;
  }

  trackHistory(_: number, entry: PlanHistoryEntry): string {
    return entry.id;
  }

  trackPlan(_: number, plan: Plan): string {
    return plan.id;
  }

  private async finish(transactionId: string, plan: Plan, running: Promise<CheckoutResult>): Promise<void> {
    const result = await running;
    switch (result.outcome) {
      case 'completed':
        this.confirm(transactionId);
        return;
      case 'awaiting':
        this.purchase = { stage: 'awaiting', transactionId, plan };
        break;
      case 'cancelled':
        this.toast.info(this.translate.instant(result.message ?? 'customerApp.store.checkout.cancelled'));
        this.buyingId = null;
        break;
      default:
        this.toast.error(this.text(result.message ?? 'customerApp.store.checkout.failed'));
        this.buyingId = null;
    }
    this.cdr.markForCheck();
  }

  private confirm(transactionId: string): void {
    this.purchase = { stage: 'confirming' };
    this.store
      .confirm(transactionId)
      .pipe(finalize(() => { this.purchase = { stage: 'idle' }; this.buyingId = null; this.cdr.markForCheck(); }))
      .subscribe({
        next: (subscription) => {
          this.subscription = subscription;
          this.toast.success(this.translate.instant('customerApp.store.activated', { plan: subscription.planName }));
        },
        error: () => this.toast.error(this.translate.instant('customerApp.store.errors.confirm')),
      });
  }

  /** A translation key becomes its text; gateway text (which contains spaces) is shown as sent. */
  private text(messageOrKey: string): string {
    return messageOrKey.startsWith('customerApp.') ? this.translate.instant(messageOrKey) : messageOrKey;
  }

  private customer(): { name?: string; email?: string; phone?: string } {
    const user = this.auth.currentUser;
    return { name: user?.name, email: user?.email };
  }
}
