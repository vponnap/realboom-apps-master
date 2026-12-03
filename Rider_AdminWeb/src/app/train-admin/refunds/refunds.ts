import { Component, ElementRef, LOCALE_ID, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmountLike, RouCommonTableColumn, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { KeyValueItem, StatusTone, statusTone } from '../../shared/ui/ui.constants';
import { TrainBooking } from '../bookings/bookings.models';
import { formatDateTime, formatTrainMoney } from '../bookings/bookings.service';
import {
  BOOKING_STATUS_LABEL_KEYS,
  BOOKING_STATUS_TONES,
  PAYMENT_STATUS_LABEL_KEYS,
  PAYMENT_STATUS_TONES,
  REFUND_STATUS_LABEL_KEYS,
  REFUND_STATUS_TONES,
} from '../bookings/bookings.constants';
import { RefundActionsService } from './refund-actions.service';
import {
  PERMISSION_REFUNDS,
  REFUND_CELL_SEPARATOR,
  REFUND_DATE_FORMAT,
  REFUND_DETAIL_SECTIONS,
  REFUND_LIST_LIMIT,
  REFUND_SEARCH_MAX_LENGTH,
  REFUND_STAT_CARDS,
  REFUND_STATUS_FILTERS,
  REFUND_TABLE_COLUMNS,
  RefundStatCard,
} from './refunds.constants';
import { RefundFilter } from './refunds.models';
import { TrainRefundsService, matchesRefundQuery } from './refunds.service';

/** Refund list: server filters (refund status, flagged), client search, per-row sync / refund (inline confirmation), sync-all, in-page detail. */
@Component({
  selector: 'app-train-admin-refunds',
  standalone: false,
  templateUrl: './refunds.html',
  styleUrl: './refunds.scss',
})
export class TrainAdminRefunds implements OnInit, OnDestroy {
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
  private scrollY = 0;
  private returnFocusTo: HTMLElement | null = null;

  @ViewChild('heading') private heading?: ElementRef<HTMLElement>;

  readonly statusFilters = REFUND_STATUS_FILTERS;
  readonly limit = REFUND_LIST_LIMIT;
  readonly searchMax = REFUND_SEARCH_MAX_LENGTH;
  readonly columns: RouCommonTableColumn<TrainBooking>[] = this.buildColumns();

  filter: RefundFilter = { refundStatus: '', flagged: false };
  query = '';
  all: TrainBooking[] = [];
  loading = false;
  loadError = '';
  syncingAll = false;
  /** Booking id with a running per-row action. */
  busyId = '';
  lastUpdated: Date | null = null;
  selected: TrainBooking | null = null;
  detailRows: KeyValueItem[] = [];
  detailSections: { titleKey: string; icon: string; rows: KeyValueItem[] }[] = [];
  /** Row awaiting inline refund confirmation. */
  pendingRefund: TrainBooking | null = null;
  refundText = { title: '', message: '' };

  get canManage(): boolean {
    return this.auth.canAccess(PERMISSION_REFUNDS);
  }

  get rows(): TrainBooking[] {
    return this.all.filter((r) => matchesRefundQuery(r, this.query));
  }

  get hasFilters(): boolean {
    return !!(this.query || this.filter.refundStatus || this.filter.flagged);
  }

  /** Value of a stat card, counted over the loaded rows (the server already applied the status/flagged filters). */
  statValue(card: RefundStatCard): number {
    if (card.kind === 'total') return this.all.length;
    if (card.kind === 'flagged') return this.all.filter((r) => !!r.refundFlaggedAt).length;
    return this.all.filter((r) => r.refundStatus === card.status).length;
  }

  /** Headline cards above the list, recomputed from the loaded rows. */
  get statCards(): RouStatCardItem[] {
    return REFUND_STAT_CARDS.map((card) => ({
      label: this.translate.instant(card.labelKey),
      value: this.statValue(card),
      icon: card.icon,
      tone: card.tone,
    }));
  }

  /** Empty-table message: distinguishes "no refunds" from "nothing matches the search". */
  get emptyKey(): string {
    return this.all.length ? 'adminTrainRefunds.emptySearch' : 'adminTrainRefunds.empty';
  }

  clearFilters(): void {
    this.query = '';
    this.filter = { refundStatus: '', flagged: false };
    this.load();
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
      .list(this.filter)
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
          this.loadError = this.errors.messageFor(e, 'adminTrainRefunds.loadError');
        },
      });
  }

  syncAll(): void {
    if (this.syncingAll) return;
    this.syncingAll = true;
    this.service
      .syncAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.syncingAll = false;
          this.notifier.success(this.translate.instant('adminTrainRefunds.toast.syncedAll', { count: res.updated }));
          this.load();
        },
        error: (e: unknown) => {
          this.syncingAll = false;
          this.errors.notify(e, 'adminTrainRefunds.errors.syncAll');
        },
      });
  }

  syncOne(row: TrainBooking): void {
    if (this.busyId) return;
    this.busyId = row.id;
    this.service
      .syncOne(row.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.busyId = '';
          this.notifier.success(this.translate.instant('adminTrainRefunds.toast.synced'));
          this.load();
        },
        error: (e: unknown) => {
          this.busyId = '';
          this.errors.notify(e, 'adminTrainRefunds.errors.sync');
        },
      });
  }

  /** Opens the inline confirmation bar. */
  refund(row: TrainBooking): void {
    if (this.busyId) return;
    this.refundText = this.actionsSvc.confirmText(row, 'cancellation');
    this.pendingRefund = row;
  }

  runRefund(): void {
    const row = this.pendingRefund;
    if (!row || this.busyId) return;
    this.busyId = row.id;
    this.actionsSvc
      .execute(row, 'cancellation')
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
          this.errors.notify(e, 'adminTrainRefunds.errors.refund');
        },
      });
  }

  canRefund(row: TrainBooking): boolean {
    return this.actionsSvc.canRefund(row);
  }

  canSync(row: TrainBooking): boolean {
    return row.refundStatus === 'PENDING' || row.refundStatus === 'PROCESSING';
  }

  open(row: TrainBooking): void {
    this.returnFocusTo = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    this.scrollY = window.scrollY;
    this.selected = row;
    this.detailRows = this.buildDetail(row);
    this.detailSections = REFUND_DETAIL_SECTIONS.map((sec) => ({
      titleKey: sec.titleKey,
      icon: sec.icon,
      rows: this.detailRows.filter((r) => sec.fields.includes(r.labelKey ?? '')),
    }));
    window.scrollTo({ top: 0 });
    setTimeout(() => this.heading?.nativeElement.focus());
  }

  /** Back to the list; filters, search and scroll stay as they were and focus returns to the row. */
  closeDetail(): void {
    this.selected = null;
    setTimeout(() => {
      window.scrollTo({ top: this.scrollY });
      this.returnFocusTo?.focus({ preventScroll: true });
    });
  }

  get detailTitle(): string {
    return this.translate.instant('adminTrainRefunds.drawer.title');
  }

  money(value: RouAmountLike): string {
    return formatTrainMoney(value);
  }

  refundLabel(code: string | null): string {
    return this.labelOf(REFUND_STATUS_LABEL_KEYS, code);
  }

  refundTone(code: string | null): StatusTone {
    return statusTone(REFUND_STATUS_TONES, code);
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

  private buildColumns(): RouCommonTableColumn<TrainBooking>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const join = (...parts: (string | null | undefined)[]): string => parts.filter(Boolean).join(REFUND_CELL_SEPARATOR);
    const renders: Readonly<Record<string, (row: TrainBooking) => string>> = {
      userName: (row) => join(row.userName || none(), row.userPhone),
      pnr: (row) => join(row.pnr || none(), row.id),
      bookingDate: (row) => join(this.dateCell(row.bookingDate), this.statusLabel(row.bookingStatus)),
      amount: (row) => join(formatTrainMoney(row.amount), this.paymentLabel(row.paymentStatus)),
      refundStatus: (row) => join(this.refundLabel(row.refundStatus) || none(), this.dateCell(row.refundedAt)),
      refundAmount: (row) => formatTrainMoney(row.refundAmount),
      refundedAmount: (row) => formatTrainMoney(row.refundedAmount),
    };
    return REFUND_TABLE_COLUMNS.map((def) => ({ key: def.key, label: this.translate.instant(def.labelKey), render: renders[def.key] }));
  }

  private dateCell(value: string | null): string {
    if (!value) return '';
    try {
      return this.rouTimezone.formatDateTime(value, REFUND_DATE_FORMAT, this.locale) || value;
    } catch {
      return value;
    }
  }

  private buildDetail(b: TrainBooking): KeyValueItem[] {
    const row = (labelKey: string, value: string | number | null | undefined, extra: Partial<KeyValueItem> = {}): KeyValueItem => ({
      labelKey: `adminTrainRefunds.fields.${labelKey}`,
      value,
      ...extra,
    });
    return [
      row('pnr', b.pnr),
      row('bookingId', b.id, { mono: true, copyable: true }),
      row('user', [b.userName, b.userPhone].filter(Boolean).join(' · ')),
      row('amount', formatTrainMoney(b.amount)),
      row('paymentStatus', this.paymentLabel(b.paymentStatus), { tone: statusTone(PAYMENT_STATUS_TONES, b.paymentStatus) }),
      row('bookingStatus', this.statusLabel(b.bookingStatus), { tone: statusTone(BOOKING_STATUS_TONES, b.bookingStatus) }),
      row('refundStatus', this.refundLabel(b.refundStatus), { tone: statusTone(REFUND_STATUS_TONES, b.refundStatus) }),
      row('refundEligible', this.translate.instant(b.refundEligible ? 'adminShared.fields.yes' : 'adminShared.fields.no')),
      row('refundAmount', formatTrainMoney(b.refundAmount)),
      row('refundedAmount', formatTrainMoney(b.refundedAmount)),
      row('refundedOn', formatDateTime(b.refundedAt, this.rouTimezone.effectiveTimezone())),
      row('flaggedAt', formatDateTime(b.refundFlaggedAt, this.rouTimezone.effectiveTimezone())),
      row('razorpayPayment', b.razorpayPaymentId, { mono: true, copyable: true }),
      row('razorpayRefund', b.razorpayRefundId, { mono: true, copyable: true }),
      row('failureReason', b.failureReason),
    ];
  }

  private labelOf(map: Readonly<Record<string, string>>, code: string | null): string {
    if (!code) return '';
    const key = map[code];
    return key ? this.translate.instant(key) : code;
  }
}
