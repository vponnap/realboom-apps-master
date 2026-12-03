import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouAmountLike, RouCommonTableColumn, RouStatCardItem, RouTimezoneService, rouAmount, rouAmountCode, rouAmountValue } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { StatusTone, statusTone } from '../../shared/ui/ui.constants';
import { TrainBooking } from '../bookings/bookings.models';
import { formatTrainMoney } from '../bookings/bookings.service';
import {
  BOOKING_STATUS_LABEL_KEYS,
  CURRENCY_CODE,
  BOOKING_STATUS_TONES,
  PAYMENT_STATUS_LABEL_KEYS,
  PAYMENT_STATUS_TONES,
} from '../bookings/bookings.constants';
import { RefundActionsService } from '../refunds/refund-actions.service';
import { TrainRefundsService, matchesRefundQuery } from '../refunds/refunds.service';
import {
  PERMISSION_REFUNDS,
  STUCK_CELL_SEPARATOR,
  STUCK_DATE_TIME_FORMAT,
  STUCK_LIST_LIMIT,
  STUCK_SEARCH_MAX_LENGTH,
  STUCK_STAT_CARDS,
  STUCK_TABLE_COLUMNS,
  StuckStatKind,
} from './stuck-payments.constants';

/** Captured payments that never got a ticket: re-check with IRCTC or refund the Razorpay payment. */
@Component({
  selector: 'app-train-admin-stuck-payments',
  standalone: false,
  templateUrl: './stuck-payments.html',
  styleUrl: './stuck-payments.scss',
})
export class TrainAdminStuckPayments implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(TrainRefundsService);
  private readonly actionsSvc = inject(RefundActionsService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  readonly translate = inject(TranslateService);
  private readonly auth = inject(AuthService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private loadSeq = 0;

  readonly limit = STUCK_LIST_LIMIT;
  readonly searchMax = STUCK_SEARCH_MAX_LENGTH;
  readonly columns: RouCommonTableColumn<TrainBooking>[] = this.buildColumns();

  query = '';
  all: TrainBooking[] = [];
  loading = false;
  loadError = '';
  busyId = '';
  /** Row awaiting inline refund confirmation. */
  pendingRefund: TrainBooking | null = null;
  refundText = { title: '', message: '' };
  lastUpdated: Date | null = null;

  get canManage(): boolean {
    return this.auth.canAccess(PERMISSION_REFUNDS);
  }

  get rows(): TrainBooking[] {
    return this.all.filter((r) => matchesRefundQuery(r, this.query));
  }

  /** Sum of the amounts of every loaded stuck payment (money held without a ticket). */
  get totalAmount(): RouAmount {
    const sum = this.all.reduce((total, r) => total + (rouAmountValue(r.amount) ?? 0), 0);
    return rouAmount(sum, rouAmountCode(this.all.find((r) => r.amount)?.amount, CURRENCY_CODE));
  }

  /** Loaded rows that can be refunded right now. */
  get refundableCount(): number {
    return this.all.filter((r) => this.actionsSvc.canRefund(r)).length;
  }

  /** Headline tiles, recomputed from the loaded rows. */
  get statCards(): RouStatCardItem[] {
    return STUCK_STAT_CARDS.map((card) => ({
      label: this.translate.instant(card.labelKey),
      value: this.statValue(card.kind),
      icon: card.icon,
      tone: card.tone,
    }));
  }

  /** Empty-table message: distinguishes "nothing stuck" from "nothing matches the search". */
  get emptyKey(): string {
    return this.all.length ? 'adminTrainStuck.emptySearch' : 'adminTrainStuck.empty';
  }

  get hasFilters(): boolean {
    return !!this.query;
  }

  clearFilters(): void {
    this.query = '';
  }

  get capped(): boolean {
    return this.all.length >= this.limit;
  }

  ngOnInit(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    const seq = ++this.loadSeq;
    this.loading = true;
    this.loadError = '';
    this.service
      .stuck()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (rows) => {
          if (seq !== this.loadSeq) return;
          this.all = rows;
          this.loading = false;
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => {
          if (seq !== this.loadSeq) return;
          this.loading = false;
          this.all = [];
          this.loadError = this.errors.messageFor(e, 'adminTrainStuck.loadError');
        },
      });
  }

  /** Re-checks the booking with IRCTC (it may have been confirmed since). */
  recheck(row: TrainBooking): void {
    if (this.busyId) return;
    this.busyId = row.id;
    this.service
      .syncOne(row.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.busyId = '';
          this.notifier.success(this.translate.instant('adminTrainStuck.toast.rechecked'));
          this.load();
        },
        error: (e: unknown) => {
          this.busyId = '';
          this.errors.notify(e, 'adminTrainStuck.errors.recheck');
        },
      });
  }

  /** Opens the inline confirmation bar for refunding the whole Razorpay payment. */
  resolve(row: TrainBooking): void {
    if (this.busyId) return;
    this.refundText = this.actionsSvc.confirmText(row, 'payment');
    this.pendingRefund = row;
  }

  /** Refunds the payment after the inline confirmation (idempotent). */
  runRefund(): void {
    const row = this.pendingRefund;
    if (!row || this.busyId) return;
    this.busyId = row.id;
    this.actionsSvc
      .execute(row, 'payment')
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.busyId = '';
          this.pendingRefund = null;
          const outcome = this.actionsSvc.describe(res);
          if (outcome.info) this.notifier.info(outcome.text);
          else this.notifier.success(outcome.text);
          this.load();
        },
        error: (e: unknown) => {
          this.busyId = '';
          this.errors.notify(e, 'adminTrainStuck.errors.refund');
        },
      });
  }

  canResolve(row: TrainBooking): boolean {
    return this.actionsSvc.canRefund(row);
  }

  money(value: RouAmountLike): string {
    return formatTrainMoney(value);
  }

  paymentLabel(code: string | null): string {
    return this.labelOf(PAYMENT_STATUS_LABEL_KEYS, code);
  }

  paymentTone(code: string | null): StatusTone {
    return statusTone(PAYMENT_STATUS_TONES, code);
  }

  statusLabel(code: string | null): string {
    return this.labelOf(BOOKING_STATUS_LABEL_KEYS, code);
  }

  statusTone(code: string | null): StatusTone {
    return statusTone(BOOKING_STATUS_TONES, code);
  }

  private statValue(kind: StuckStatKind): number | string {
    if (kind === 'count') return this.all.length;
    if (kind === 'amount') return formatTrainMoney(this.totalAmount);
    return this.refundableCount;
  }

  private buildColumns(): RouCommonTableColumn<TrainBooking>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const join = (...parts: (string | null | undefined)[]): string => parts.filter(Boolean).join(STUCK_CELL_SEPARATOR);
    const renders: Readonly<Record<string, (row: TrainBooking) => string>> = {
      userName: (row) => join(row.userName || none(), row.userPhone),
      pnr: (row) => join(row.pnr || none(), row.id),
      bookingDate: (row) => this.dateCell(row.bookingDate),
      amount: (row) => formatTrainMoney(row.amount),
      paymentStatus: (row) => join(this.paymentLabel(row.paymentStatus), this.statusLabel(row.bookingStatus)),
      transactionId: (row) => row.transactionId || row.razorpayPaymentId || '',
    };
    return STUCK_TABLE_COLUMNS.map((def) => ({ key: def.key, label: this.translate.instant(def.labelKey), render: renders[def.key] }));
  }

  private dateCell(value: string | null): string {
    if (!value) return '';
    try {
      return this.rouTimezone.formatDateTime(value, STUCK_DATE_TIME_FORMAT, this.locale) || value;
    } catch {
      return value;
    }
  }

  private labelOf(map: Readonly<Record<string, string>>, code: string | null): string {
    if (!code) return '';
    const key = map[code];
    return key ? this.translate.instant(key) : code;
  }
}
