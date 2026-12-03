import { ChangeDetectorRef, Component, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouAmountLike, RouMoneyPipe, rouAmountCode, rouAmountValue } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { PaymentService, PaymentStateTransition, PaymentTransaction } from '../../shared/services/payment.service';
import {
  PAYMENT_METHOD_LABEL_KEYS,
  PAYMENT_STATUS_META,
  SUCCESS_STATUSES,
  STATUS_TONE_CLASS,
} from '../transaction-detail/transaction-detail.constants';

/** Body class that switches the print stylesheet on, so other pages never print as an invoice. */
const PRINT_BODY_CLASS = 'printing-txn-invoice';

/**
 * Printable invoice for one payment (Rider_PaymentService data via AdminAPI): who paid what for
 * which ride, how, and the payment's lifecycle. Route: finance/transactions/:id/invoice. "Print"
 * opens the browser's print dialog, which also offers Save as PDF.
 */
@Component({
  selector: 'app-transaction-invoice',
  standalone: false,
  templateUrl: './transaction-invoice.html',
  styleUrl: './transaction-invoice.scss',
  // The print rules must reach elements outside this component (the app shell), so they cannot be
  // view-encapsulated; they are all scoped under PRINT_BODY_CLASS instead.
  encapsulation: ViewEncapsulation.None,
})
export class TransactionInvoice implements OnInit, OnDestroy {
  private readonly money = new RouMoneyPipe();
  id = '';
  payment: PaymentTransaction | null = null;
  transitions: PaymentStateTransition[] = [];
  loading = true;
  loadError = '';
  readonly issuedOn = new Date();

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private paymentSvc: PaymentService,
    private translate: TranslateService,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    document.body.classList.add(PRINT_BODY_CLASS);
    this.id = this.route.snapshot.paramMap.get('id') || '';
    this.load();
  }

  ngOnDestroy(): void {
    document.body.classList.remove(PRINT_BODY_CLASS);
  }

  load(): void {
    if (!this.id) {
      this.loading = false;
      this.loadError = this.translate.instant('adminFinance.transactionDetail.notFound');
      return;
    }
    this.loading = true;
    this.loadError = '';
    this.paymentSvc.getTransaction(this.id)
      .pipe(finalize(() => { this.loading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (payment) => {
          if (!payment || !payment.paymentId) {
            this.loadError = this.translate.instant('adminFinance.transactionDetail.notFound');
            return;
          }
          this.payment = payment;
          this.paymentSvc.getStateTransitions(payment.paymentId).subscribe({
            next: (list) => { this.transitions = list; this.cdr.detectChanges(); },
            error: () => { this.transitions = []; this.cdr.detectChanges(); },
          });
        },
        error: (err) => {
          this.loadError = err?.error?.detail || err?.error?.message
            || this.translate.instant('adminFinance.transactionDetail.loadFailed');
        },
      });
  }

  print(): void {
    window.print();
  }

  back(): void {
    this.router.navigate(['..'], { relativeTo: this.route });
  }

  /** Whether the money has been received; otherwise the invoice says it is not a proof of payment. */
  get isPaid(): boolean {
    return SUCCESS_STATUSES.includes((this.payment?.status || '').toUpperCase());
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

  methodLabel(code: string | null | undefined): string {
    if (!code) return '—';
    const key = PAYMENT_METHOD_LABEL_KEYS[code.toUpperCase()];
    return key ? this.translate.instant(key) : code;
  }
}
