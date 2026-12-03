import { AfterViewInit, Component, ElementRef, EventEmitter, Input, OnChanges, OnDestroy, Output, SimpleChanges, ViewChild, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Observable, Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { KeyValueItem, StatusTone, statusTone } from '../../shared/ui/ui.constants';
import { TrainRefundsService } from '../refunds/refunds.service';
import { REFUND_RESULT_LABEL_KEYS } from '../refunds/refunds.constants';
import { TrainReconciliationService } from '../reconciliation/reconciliation.service';
import { RefundActionResult } from '../refunds/refunds.models';
import { BookingActionState, BookingTimelineEntry, PriceLine, TrainBooking, TrainPassenger } from './bookings.models';
import {
  BOOKING_STATUS_LABEL_KEYS,
  BOOKING_STATUS_TONES,
  NO_BOOKING_ACTIONS,
  PASSENGER_STATUS_LABEL_KEYS,
  PASSENGER_TABLE_COLUMNS,
  PAYMENT_STATUS_LABEL_KEYS,
  PAYMENT_STATUS_TONES,
  PERMISSION_REFUNDS,
  REASON_MAX_LENGTH,
  RECONCILE_RESULT_LABEL_KEYS,
  REFUND_STATUS_LABEL_KEYS,
  REFUND_STATUS_TONES,
} from './bookings.constants';
import {
  TrainBookingsService,
  bookingActionState,
  bookingTimeline,
  buildPassengerToken,
  chargeEntries,
  fareRows,
  formatDateTime,
  formatTrainMoney,
  isCancelPending,
} from './bookings.service';

type BusyAction = 'refund' | 'sync' | 'reconcile' | 'cancel' | 'charges' | 'ticket' | '';

/** Booking in-page detail section: customer, journey, passengers, payment, fare, refund, timeline and admin actions. */
@Component({
  selector: 'app-train-admin-booking-drawer',
  standalone: false,
  templateUrl: './booking-drawer.html',
  styleUrl: './booking-drawer.scss',
})
export class TrainAdminBookingDrawer implements OnChanges, AfterViewInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly bookings = inject(TrainBookingsService);
  private readonly refunds = inject(TrainRefundsService);
  private readonly reconciliation = inject(TrainReconciliationService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  readonly translate = inject(TranslateService);
  private readonly auth = inject(AuthService);
  private readonly destroy$ = new Subject<void>();
  private detailSeq = 0;

  @ViewChild('heading') private heading?: ElementRef<HTMLElement>;

  @Input() booking: TrainBooking | null = null;
  @Output() closed = new EventEmitter<void>();
  /** Something changed on the server (refund, sync, reconcile, cancel). */
  @Output() changed = new EventEmitter<void>();
  /** Fresh detail fetched for the open booking. */
  @Output() refreshed = new EventEmitter<TrainBooking>();

  actions: BookingActionState = NO_BOOKING_ACTIONS;
  readonly passengerColumns: RouCommonTableColumn<TrainPassenger>[] = this.buildPassengerColumns();
  customerRows: KeyValueItem[] = [];
  journeyRows: KeyValueItem[] = [];
  paymentRows: KeyValueItem[] = [];
  refundRows: KeyValueItem[] = [];
  heroRows: KeyValueItem[] = [];
  fare: PriceLine[] = [];
  timeline: BookingTimelineEntry[] = [];
  passengers: TrainPassenger[] = [];
  busy: BusyAction = '';
  detailError = '';

  cancelOpen = false;
  /** Inline confirmations (no modals). */
  pendingRefund: 'payment' | 'cancellation' | null = null;
  confirmingCancel = false;
  /** Passenger positions chosen for the cancel/preview. */
  selectedPassengers: boolean[] = [];
  charges: { key: string; value: string }[] | null = null;
  readonly reasonMax = REASON_MAX_LENGTH;

  ngOnChanges(changes: SimpleChanges): void {
    const change = changes['booking'];
    if (!change) return;
    const prev = change.previousValue as TrainBooking | null;
    const next = change.currentValue as TrainBooking | null;
    if (prev?.id !== next?.id) this.resetPanels();
    this.rebuild();
    // Refresh the full detail only when a different booking is opened (refreshed rows carry the same id).
    if (next && prev?.id !== next.id) this.fetchDetail(next.id);
  }

  ngAfterViewInit(): void {
    setTimeout(() => this.heading?.nativeElement.focus());
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  get title(): string {
    return this.translate.instant('adminTrainBookings.drawer.title');
  }

  get canManage(): boolean {
    return this.auth.canAccess(PERMISSION_REFUNDS);
  }

  get anyAction(): boolean {
    const a = this.actions;
    return this.canManage && (a.refundCancelled || a.refundPayment || a.syncRefund || a.reconcile || a.cancel) || a.ticket;
  }

  get hasSelection(): boolean {
    return this.selectedPassengers.some(Boolean);
  }

  get statusLabel(): string {
    return this.label(BOOKING_STATUS_LABEL_KEYS, this.booking?.bookingStatus);
  }

  get statusTone(): StatusTone {
    return statusTone(BOOKING_STATUS_TONES, this.booking?.bookingStatus);
  }

  get paymentLabel(): string {
    return this.label(PAYMENT_STATUS_LABEL_KEYS, this.booking?.paymentStatus);
  }

  get paymentTone(): StatusTone {
    return statusTone(PAYMENT_STATUS_TONES, this.booking?.paymentStatus);
  }

  passengerLabel(p: TrainPassenger): string {
    return this.label(PASSENGER_STATUS_LABEL_KEYS, p.status);
  }

  /** A passenger already cancelled cannot be picked again. */
  isPassengerCancelled(p: TrainPassenger): boolean {
    return PASSENGER_STATUS_LABEL_KEYS[p.status] === BOOKING_STATUS_LABEL_KEYS['Cancelled'];
  }

  togglePassenger(index: number, checked: boolean): void {
    const next = [...this.selectedPassengers];
    next[index] = checked;
    this.selectedPassengers = next;
    this.charges = null;
  }

  toggleCancelPanel(): void {
    this.cancelOpen = !this.cancelOpen;
    this.confirmingCancel = false;
    this.charges = null;
  }

  previewCharges(): void {
    const b = this.booking;
    if (!b || !this.hasSelection) return;
    this.run('charges', this.bookings.cancellationCharges(b.id, buildPassengerToken(this.selectedPassengers)), {
      next: (data) => {
        this.charges = chargeEntries(data);
      },
      errorKey: 'adminTrainBookings.errors.charges',
    });
  }

  /** Opens the inline confirmation (with the mandatory reason). */
  cancelBooking(): void {
    if (!this.booking || !this.hasSelection) return;
    this.pendingRefund = null;
    this.confirmingCancel = true;
  }

  runCancel(reason: string): void {
    const b = this.booking;
    if (!b || !this.hasSelection || !reason) return;
    this.run('cancel', this.bookings.cancel(b.id, buildPassengerToken(this.selectedPassengers), reason), {
      next: (data) => {
        if (isCancelPending(data)) this.notifier.warning(this.translate.instant('adminTrainBookings.toast.cancelPending'));
        else this.notifier.success(this.translate.instant('adminTrainBookings.toast.cancelled'));
        this.cancelOpen = false;
        this.confirmingCancel = false;
        this.charges = null;
        this.afterAction();
      },
      errorKey: 'adminTrainBookings.errors.cancel',
    });
  }

  refundCancelled(): void {
    this.confirmingCancel = false;
    this.pendingRefund = 'cancellation';
  }

  refundPayment(): void {
    this.confirmingCancel = false;
    this.pendingRefund = 'payment';
  }

  syncRefund(): void {
    const b = this.booking;
    if (!b) return;
    this.run('sync', this.refunds.syncOne(b.id), {
      next: () => {
        this.notifier.success(this.translate.instant('adminTrainBookings.toast.synced'));
        this.afterAction();
      },
      errorKey: 'adminTrainBookings.errors.sync',
    });
  }

  reconcileNow(): void {
    const b = this.booking;
    if (!b) return;
    this.run('reconcile', this.reconciliation.retry(b.id), {
      next: (outcome) => {
        const key = RECONCILE_RESULT_LABEL_KEYS[outcome.result];
        const result = key ? this.translate.instant(key) : outcome.result;
        this.notifier.info(this.translate.instant('adminTrainBookings.toast.reconciled', { result, notes: outcome.notes ?? '' }));
        this.afterAction();
      },
      errorKey: 'adminTrainBookings.errors.reconcile',
    });
  }

  downloadTicket(): void {
    const b = this.booking;
    if (!b) return;
    this.run('ticket', this.bookings.downloadTicket(b.id), { next: () => undefined, errorKey: 'adminTrainBookings.errors.ticket' });
  }

  close(): void {
    this.closed.emit();
  }

  trackByIndex(index: number): number {
    return index;
  }

  refundParams(b: TrainBooking): Record<string, string> {
    return { amount: formatTrainMoney(b.refundAmount ?? b.amount), pnr: b.pnr ?? b.id, user: b.userName ?? '' };
  }

  runRefund(mode: 'payment' | 'cancellation'): void {
    const b = this.booking;
    if (!b) return;
    const call = (id: string): Observable<RefundActionResult> =>
      mode === 'payment' ? this.refunds.refundPayment(id) : this.refunds.refundCancellation(id);
    this.run('refund', call(b.id), {
      next: (res) => {
        const key = REFUND_RESULT_LABEL_KEYS[res.status];
        const text = res.message || (key ? this.translate.instant(key) : res.status);
        if (res.status === 'ALREADY_REFUNDED') this.notifier.info(text);
        else this.notifier.success(text);
        this.pendingRefund = null;
        this.afterAction();
      },
      errorKey: 'adminTrainBookings.errors.refund',
    });
  }

  private run<T>(action: BusyAction, source: Observable<T>, handlers: { next: (value: T) => void; errorKey: string }): void {
    if (this.busy) return;
    this.busy = action;
    source.pipe(takeUntil(this.destroy$)).subscribe({
      next: (value) => {
        this.busy = '';
        handlers.next(value);
      },
      error: (e: unknown) => {
        this.busy = '';
        this.errors.notify(e, handlers.errorKey);
      },
    });
  }

  private afterAction(): void {
    this.changed.emit();
    if (this.booking) this.fetchDetail(this.booking.id);
  }

  private fetchDetail(id: string): void {
    const seq = ++this.detailSeq;
    this.detailError = '';
    this.bookings
      .byId(id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (fresh) => {
          if (seq !== this.detailSeq || this.booking?.id !== fresh.id) return;
          this.refreshed.emit(fresh);
        },
        error: (e: unknown) => {
          if (seq === this.detailSeq) this.detailError = this.errors.messageFor(e, 'adminTrainBookings.drawer.loadError');
        },
      });
  }

  private resetPanels(): void {
    this.cancelOpen = false;
    this.pendingRefund = null;
    this.confirmingCancel = false;
    this.charges = null;
    this.selectedPassengers = [];
    this.detailError = '';
    this.busy = '';
  }

  /** Passenger table headings in the current language plus the plain-text cell renderers. */
  private buildPassengerColumns(): RouCommonTableColumn<TrainPassenger>[] {
    const renderers: Readonly<Record<string, (p: TrainPassenger) => string>> = {
      age: (p) => this.translate.instant('adminTrainBookings.passengerLine', { age: p.age }),
      status: (p) => this.passengerLabel(p),
    };
    return PASSENGER_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renderers[c.key] }));
  }

  private label(map: Readonly<Record<string, string>>, code: string | null | undefined): string {
    if (!code) return '';
    const key = map[code];
    return key ? this.translate.instant(key) : code;
  }

  private row(labelKey: string, value: string | number | null | undefined, opts: Partial<KeyValueItem> = {}): KeyValueItem {
    return { labelKey: `adminTrainBookings.fields.${labelKey}`, value, ...opts };
  }

  private rebuild(): void {
    const b = this.booking;
    if (!b) {
      this.actions = NO_BOOKING_ACTIONS;
      this.customerRows = this.journeyRows = this.paymentRows = this.refundRows = this.heroRows = [];
      this.fare = [];
      this.timeline = [];
      this.passengers = [];
      return;
    }
    this.actions = bookingActionState(b);
    this.passengers = b.passengers ?? [];
    this.fare = fareRows(b.priceBreakdown);
    this.timeline = bookingTimeline(b);
    this.heroRows = [
      this.row('amountPaid', formatTrainMoney(b.amount)),
      this.row('bookedOn', formatDateTime(b.bookingDate, this.rouTimezone.effectiveTimezone())),
      this.row('quota', b.quota),
    ];
    this.customerRows = [
      this.row('name', b.userName),
      this.row('phone', b.userPhone),
      this.row('userId', b.userId, { mono: true, copyable: true }),
      this.row('irctcUser', b.irctcUser),
    ];
    this.journeyRows = [
      this.row('train', [b.trainNumber, b.trainName].filter(Boolean).join(' ')),
      this.row('from', [b.from, b.fromName].filter(Boolean).join(' ')),
      this.row('to', [b.to, b.toName].filter(Boolean).join(' ')),
      this.row('distance', b.distance ? this.translate.instant('adminTrainBookings.km', { distance: b.distance }) : ''),
      this.row('journeyDate', b.journeyDate),
      this.row('class', b.travelClass),
      this.row('boarding', b.boardingPoint),
    ];
    this.paymentRows = [
      this.row('method', b.paymentMethod),
      this.row('txnId', b.transactionId, { mono: true, copyable: true }),
      this.row('irctcTxn', b.irctcTxnId, { mono: true, copyable: true }),
      this.row('rzpOrder', b.razorpayOrderId, { mono: true, copyable: true }),
      this.row('rzpPayment', b.razorpayPaymentId, { mono: true, copyable: true }),
      this.row('rzpRefund', b.razorpayRefundId, { mono: true, copyable: true }),
    ];
    this.refundRows = [
      this.row('refundEligible', this.translate.instant(b.refundEligible ? 'adminShared.fields.yes' : 'adminShared.fields.no')),
      this.row('refundAmount', formatTrainMoney(b.refundAmount)),
      this.row('refundedAmount', formatTrainMoney(b.refundedAmount)),
      this.row('refundedOn', formatDateTime(b.refundedAt, this.rouTimezone.effectiveTimezone())),
      this.row('refundFlaggedAt', formatDateTime(b.refundFlaggedAt, this.rouTimezone.effectiveTimezone())),
      this.row('refundStatus', this.label(REFUND_STATUS_LABEL_KEYS, b.refundStatus), {
        tone: statusTone(REFUND_STATUS_TONES, b.refundStatus),
      }),
    ];
  }
}
