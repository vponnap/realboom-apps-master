import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouAmountLike, RouMoneyPipe, rouAmountCode, rouAmountValue } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { NotificationService } from '../../shared/services/notification-service';
import { PaymentService, PaymentStateTransition, PaymentTransaction } from '../../shared/services/payment.service';
import {
  DEFAULT_REFUND_REASON,
  DETAIL_SECTIONS,
  DetailField,
  DetailSection,
  PAYMENT_METHOD_LABEL_KEYS,
  PAYMENT_STATUS_META,
  PENDING_STATUSES,
  REFUNDABLE_STATUSES,
  STATUS_TONE_CLASS,
  TRANSITION_SOURCE_LABEL_KEYS,
} from './transaction-detail.constants';

/**
 * Full-page view of one ride payment, read from Rider_PaymentService (payment record plus its
 * receipt), with the refund action. Route: finance/transactions/:id[?action=refund], where :id is
 * the Rider_PaymentService payment id.
 */
@Component({
  selector: 'app-transaction-detail',
  standalone: false,
  templateUrl: './transaction-detail.html',
  styleUrl: './transaction-detail.scss',
})
export class TransactionDetail implements OnInit {
  readonly sections: DetailSection[] = DETAIL_SECTIONS;
  private readonly money = new RouMoneyPipe();

  id = '';
  payment: PaymentTransaction | null = null;
  transitions: PaymentStateTransition[] = [];
  inquiring = false;
  loading = true;
  loadError = '';
  refunding = false;
  submitting = false;
  lastUpdated: Date | null = null;

  readonly refundForm: FormGroup;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private fb: FormBuilder,
    private paymentSvc: PaymentService,
    private notify: NotificationService,
    private translate: TranslateService,
    private cdr: ChangeDetectorRef,
  ) {
    this.refundForm = this.fb.group({
      amount: [null],
      reason: [DEFAULT_REFUND_REASON, Validators.required],
    });
  }

  ngOnInit(): void {
    this.id = this.route.snapshot.paramMap.get('id') || '';
    this.load(this.route.snapshot.queryParamMap.get('action') === 'refund');
  }

  get status(): string {
    return (this.payment?.status || '').toUpperCase();
  }

  /** The payment is still waiting on the gateway; its webhook may never have arrived. */
  get canInquire(): boolean {
    return !!this.payment && PENDING_STATUSES.includes(this.status);
  }

  get canRefund(): boolean {
    return !!this.payment && REFUNDABLE_STATUSES.includes(this.status);
  }

  /** Reads the payment from Rider_PaymentService via AdminAPI (GET /payment/inq). */
  load(openRefund = false): void {
    if (!this.id) {
      this.loading = false;
      this.loadError = this.t('transactionDetail.notFound');
      return;
    }
    this.loading = true;
    this.loadError = '';
    this.paymentSvc.getTransaction(this.id)
      .pipe(finalize(() => { this.loading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (payment) => {
          // An unknown id comes back as an empty body rather than an error.
          if (!payment || !payment.paymentId) {
            this.loadError = this.t('transactionDetail.notFound');
            return;
          }
          this.payment = payment;
          this.lastUpdated = new Date();
          this.loadTransitions();
          if (openRefund && this.canRefund) this.openRefund();
        },
        error: (err) => {
          this.loadError = err?.error?.detail || err?.error?.message || this.t('transactionDetail.loadFailed');
        },
      });
  }

  private loadTransitions(): void {
    if (!this.payment) return;
    this.paymentSvc.getStateTransitions(this.payment.paymentId).subscribe({
      next: (list) => { this.transitions = list; this.cdr.detectChanges(); },
      error: () => { this.transitions = []; this.cdr.detectChanges(); },
    });
  }

  /** Asks the gateway for the payment's live status; a payment that was in fact paid becomes CAPTURED. */
  inquire(): void {
    if (!this.payment || this.inquiring) return;
    this.inquiring = true;
    this.paymentSvc.checkStatus(this.payment.paymentId)
      .pipe(finalize(() => { this.inquiring = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: () => {
          this.notify.success(this.t('transactionDetail.inquiryOk'));
          this.load();
        },
        error: (err) => this.notify.error(err?.error?.message || err?.error?.detail || this.t('transactionDetail.inquiryFailed')),
      });
  }

  openInvoice(): void {
    this.router.navigate(['invoice'], { relativeTo: this.route });
  }

  openRefund(): void {
    this.refundForm.reset({ amount: null, reason: DEFAULT_REFUND_REASON });
    this.refunding = true;
  }

  closeRefund(): void {
    this.refunding = false;
  }

  submitRefund(): void {
    if (!this.payment || this.refundForm.invalid) { this.refundForm.markAllAsTouched(); return; }
    const { amount, reason } = this.refundForm.value;
    this.submitting = true;
    // amount is { code, value } from rou-amount-input; blank (null) refunds the whole payment.
    this.paymentSvc.refund(this.payment.paymentId, amount ?? undefined, reason)
      .pipe(finalize(() => { this.submitting = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: () => {
          this.notify.success(this.t('payments.refundOk'));
          this.refunding = false;
          this.load();
        },
        error: (err) => this.notify.error(err?.error?.detail || err?.error?.message || this.t('payments.refundFailed')),
      });
  }

  /** Back to the payments tab of Finance. */
  back(): void {
    this.router.navigate(['../..'], { relativeTo: this.route, queryParams: { tab: 'payments' } });
  }

  // ===== display helpers =====

  get visibleSections(): DetailSection[] {
    return this.payment ? this.sections.filter((section) => this.fieldsOf(section).length > 0) : [];
  }

  fieldsOf(section: DetailSection): DetailField[] {
    return section.fields.filter((f) => this.hasValue(f));
  }

  valueOf(field: DetailField): unknown {
    return (this.payment as unknown as Record<string, unknown> | null)?.[field.prop];
  }

  private hasValue(field: DetailField): boolean {
    const v = this.valueOf(field);
    return v !== null && v !== undefined && v !== '';
  }

  /** An amount in its own currency (a legacy bare number in the app currency); zero when there is none. */
  formatCurrency(amount: RouAmountLike): string {
    return this.money.transform(rouAmountValue(amount) ?? 0, rouAmountCode(amount) || null);
  }

  statusLabel(code: string | null | undefined): string {
    const meta = code ? PAYMENT_STATUS_META[code.toUpperCase()] : undefined;
    return meta ? this.translate.instant(meta.labelKey) : code || '—';
  }

  statusClass(code: string | null | undefined): string {
    const meta = code ? PAYMENT_STATUS_META[code.toUpperCase()] : undefined;
    return meta ? STATUS_TONE_CLASS[meta.tone] : 'badge-default';
  }

  methodLabel(code: unknown): string {
    if (typeof code !== 'string' || !code) return '—';
    const key = PAYMENT_METHOD_LABEL_KEYS[code.toUpperCase()];
    return key ? this.translate.instant(key) : code;
  }

  transitionSourceLabel(source: string | null | undefined): string {
    const key = source ? TRANSITION_SOURCE_LABEL_KEYS[source.toUpperCase()] : undefined;
    return key ? this.translate.instant(key) : source || '';
  }

  private t(key: string): string {
    return this.translate.instant(`adminFinance.${key}`);
  }
}
