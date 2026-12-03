import { ElementRef, SimpleChange } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { Observable, Subject, of, throwError } from 'rxjs';
import { partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { TrainReconciliationService } from '../reconciliation/reconciliation.service';
import { RefundActionResult } from '../refunds/refunds.models';
import { TrainRefundsService } from '../refunds/refunds.service';
import { TrainAdminBookingDrawer } from './booking-drawer';
import { NO_BOOKING_ACTIONS, PERMISSION_REFUNDS } from './bookings.constants';
import { TrainBooking, TrainPassenger } from './bookings.models';
import { TrainBookingsService } from './bookings.service';

const passenger = (status: string, name = 'P'): TrainPassenger =>
  partial<TrainPassenger>({ name, age: 30, gender: 'M', berth: 'LB', seat: '1', status, idType: '', idNumber: '' });

const booking = (over: Partial<TrainBooking> = {}): TrainBooking =>
  partial<TrainBooking>({
    id: 'b1', pnr: '1234567890', userName: 'Asha', userPhone: '999', userId: 'u1', trainNumber: '12345', trainName: 'Express',
    journeyDate: '2026-11-01', from: 'PUNE', fromName: 'Pune', to: 'BCT', toName: 'Mumbai', travelClass: 'SL',
    passengers: [passenger('CNF', 'A'), passenger('CAN', 'B')], amount: { code: 'INR', value: 500 }, fare: null,
    priceBreakdown: [{ label: 'Base', price: { code: 'INR', value: 400 }, subItem: false }, { label: 'Total fare', price: { code: 'INR', value: 500 }, subItem: false }],
    paymentStatus: 'Paid', paymentMethod: 'UPI', transactionId: 't1', razorpayOrderId: 'o1', razorpayPaymentId: 'p1', razorpayRefundId: null,
    refundEligible: true, refundAmount: { code: 'INR', value: 450 }, refundedAt: null, failureReason: null, bookingStatus: 'Confirmed',
    bookingDate: '2026-10-01T10:00:00Z', irctcUser: 'iu', irctcTxnId: 'itx', boardingPoint: 'PUNE', distance: 120, quota: 'GN',
    refundStatus: null, refundedAmount: null, refundFlaggedAt: null, ...over,
  });

describe('TrainAdminBookingDrawer', () => {
  const bookings = { byId: vi.fn(), cancellationCharges: vi.fn(), cancel: vi.fn(), downloadTicket: vi.fn() };
  const refunds = { syncOne: vi.fn(), refundPayment: vi.fn(), refundCancellation: vi.fn() };
  const recon = { retry: vi.fn() };
  const errors = { notify: vi.fn(), messageFor: vi.fn() };
  const notifier = { success: vi.fn(), warning: vi.fn(), info: vi.fn() };
  const auth = { canAccess: vi.fn() };
  const tz = { effectiveTimezone: vi.fn() };

  beforeEach(() => {
    vi.useFakeTimers();
    Object.values({ ...bookings, ...refunds, ...recon, ...errors, ...notifier, ...auth, ...tz }).forEach((f) => f.mockReset());
    bookings.byId.mockReturnValue(of(booking()));
    auth.canAccess.mockReturnValue(true);
    tz.effectiveTimezone.mockReturnValue('UTC');
    errors.messageFor.mockReturnValue('load failed');
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainBookingsService, useValue: bookings },
        { provide: TrainRefundsService, useValue: refunds },
        { provide: TrainReconciliationService, useValue: recon },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: AuthService, useValue: auth },
        { provide: RouTimezoneService, useValue: tz },
      ],
    });
  });
  afterEach(() => vi.useRealTimers());

  function create(initial: TrainBooking | null = null) {
    const c = TestBed.runInInjectionContext(() => new TrainAdminBookingDrawer());
    const outputs = { closed: vi.fn(), changed: vi.fn(), refreshed: vi.fn() };
    c.closed.subscribe(outputs.closed);
    c.changed.subscribe(outputs.changed);
    c.refreshed.subscribe(outputs.refreshed);
    if (initial) open(c, initial);
    return { c, outputs };
  }

  function open(c: TrainAdminBookingDrawer, next: TrainBooking | null, prev: TrainBooking | null = null): void {
    c.booking = next;
    c.ngOnChanges({ booking: new SimpleChange(prev, next, prev === null) });
  }

  it('ignores changes to other inputs', () => {
    const { c } = create();
    c.ngOnChanges({});
    expect(bookings.byId).not.toHaveBeenCalled();
  });

  it('builds the view model and fetches the detail when a booking opens', () => {
    const { c, outputs } = create(booking());
    expect(bookings.byId).toHaveBeenCalledWith('b1');
    expect(outputs.refreshed).toHaveBeenCalledTimes(1);
    expect(c.actions.cancel).toBe(true);
    expect(c.actions.ticket).toBe(true);
    expect(c.passengers).toHaveLength(2);
    expect(c.fare.map((f) => f.label)).toEqual(['Base']);
    expect(c.timeline.length).toBeGreaterThan(0);
    expect(c.heroRows).toHaveLength(3);
    expect(c.customerRows[2]).toMatchObject({ mono: true, copyable: true, value: 'u1' });
    expect(c.journeyRows[0].value).toBe('12345 Express');
    expect(c.journeyRows[3].value).toBe('adminTrainBookings.km');
    expect(c.paymentRows[1].value).toBe('t1');
    expect(c.refundRows[0].value).toBe('adminShared.fields.yes');
    expect(c.title).toBe('adminTrainBookings.drawer.title');
  });

  it('clears the view model when the booking is removed, and skips the fetch', () => {
    const { c } = create(booking());
    bookings.byId.mockClear();
    open(c, null, booking());
    expect(c.actions).toBe(NO_BOOKING_ACTIONS);
    expect(c.customerRows).toEqual([]);
    expect(c.fare).toEqual([]);
    expect(c.timeline).toEqual([]);
    expect(c.passengers).toEqual([]);
    expect(bookings.byId).not.toHaveBeenCalled();
  });

  it('keeps open panels and skips the refetch when the same booking is refreshed', () => {
    const { c } = create(booking());
    c.toggleCancelPanel();
    bookings.byId.mockClear();
    open(c, booking({ amount: { code: 'INR', value: 600 } }), booking());
    expect(c.cancelOpen).toBe(true);
    expect(bookings.byId).not.toHaveBeenCalled();
  });

  it('resets panels when a different booking opens', () => {
    const { c } = create(booking());
    c.toggleCancelPanel();
    c.togglePassenger(0, true);
    c.pendingRefund = 'payment';
    c.detailError = 'x';
    open(c, booking({ id: 'b2' }), booking());
    expect(c.cancelOpen).toBe(false);
    expect(c.selectedPassengers).toEqual([]);
    expect(c.pendingRefund).toBeNull();
    expect(c.detailError).toBe('');
    expect(bookings.byId).toHaveBeenLastCalledWith('b2');
  });

  it('shows a load error for the current detail request only', () => {
    bookings.byId.mockReturnValue(throwError(() => new Error('x')));
    const { c } = create(booking());
    expect(c.detailError).toBe('load failed');
    expect(errors.messageFor).toHaveBeenCalledWith(expect.any(Error), 'adminTrainBookings.drawer.loadError');
  });

  it('ignores stale detail responses', () => {
    const first = new Subject<TrainBooking>();
    bookings.byId.mockReturnValueOnce(first);
    const { c, outputs } = create(booking());
    bookings.byId.mockReturnValue(of(booking({ id: 'b2' })));
    open(c, booking({ id: 'b2' }), booking());
    expect(outputs.refreshed).toHaveBeenCalledTimes(1);
    first.next(booking());
    expect(outputs.refreshed).toHaveBeenCalledTimes(1);
  });

  it('ignores a detail response for a different booking', () => {
    bookings.byId.mockReturnValue(of(booking({ id: 'other' })));
    const { outputs } = create(booking());
    expect(outputs.refreshed).not.toHaveBeenCalled();
  });

  it('focuses the heading after the view initialises, and tolerates no heading', () => {
    const { c } = create();
    const focus = vi.fn();
    (c as unknown as { heading: ElementRef<HTMLElement> }).heading = new ElementRef({ focus } as unknown as HTMLElement);
    c.ngAfterViewInit();
    vi.runAllTimers();
    expect(focus).toHaveBeenCalled();
    (c as unknown as { heading?: ElementRef }).heading = undefined;
    c.ngAfterViewInit();
    expect(() => vi.runAllTimers()).not.toThrow();
  });

  it('computes permission-dependent action visibility', () => {
    const { c } = create(booking({ bookingStatus: 'Pending' }));
    expect(auth.canAccess).toHaveBeenCalledTimes(0);
    expect(c.canManage).toBe(true);
    expect(auth.canAccess).toHaveBeenCalledWith(PERMISSION_REFUNDS);
    expect(c.anyAction).toBe(true);
    auth.canAccess.mockReturnValue(false);
    expect(c.anyAction).toBe(false);
    const confirmed = create(booking()).c;
    expect(confirmed.anyAction).toBe(true);
    const idle = create(booking({ bookingStatus: 'Failed', paymentStatus: 'Unpaid' })).c;
    auth.canAccess.mockReturnValue(true);
    expect(idle.anyAction).toBe(false);
  });

  it('derives labels and tones from the statuses', () => {
    const { c } = create(booking({ bookingStatus: 'Confirmed', paymentStatus: 'Paid' }));
    expect(c.statusLabel).toBe('adminTrainBookings.enums.status.Confirmed');
    expect(c.paymentLabel).not.toBe('');
    expect(typeof c.statusTone).toBe('string');
    expect(typeof c.paymentTone).toBe('string');
    open(c, booking({ bookingStatus: 'Weird', paymentStatus: null }), booking());
    expect(c.statusLabel).toBe('Weird');
    expect(c.paymentLabel).toBe('');
    open(c, null, booking());
    expect(c.statusLabel).toBe('');
  });

  it('labels passengers and detects the cancelled ones', () => {
    const { c } = create(booking());
    expect(c.passengerLabel(passenger('CNF'))).toBe('adminTrainBookings.enums.status.Confirmed');
    expect(c.passengerLabel(passenger('WL'))).toBe('WL');
    expect(c.isPassengerCancelled(passenger('CAN'))).toBe(true);
    expect(c.isPassengerCancelled(passenger('CNF'))).toBe(false);
    const age = c.passengerColumns.find((col) => col.key === 'age')!;
    expect(age.render!(passenger('CNF'))).toBe('adminTrainBookings.passengerLine');
    const status = c.passengerColumns.find((col) => col.key === 'status')!;
    expect(status.render!(passenger('CAN'))).toBe('adminTrainBookings.enums.status.Cancelled');
  });

  it('toggles passengers and the cancel panel, clearing previewed charges', () => {
    const { c } = create(booking());
    c.charges = [{ key: 'k', value: 'v' }];
    c.togglePassenger(1, true);
    expect(c.selectedPassengers[1]).toBe(true);
    expect(c.hasSelection).toBe(true);
    expect(c.charges).toBeNull();
    c.togglePassenger(1, false);
    expect(c.hasSelection).toBe(false);
    c.confirmingCancel = true;
    c.charges = [{ key: 'k', value: 'v' }];
    c.toggleCancelPanel();
    expect(c.cancelOpen).toBe(true);
    expect(c.confirmingCancel).toBe(false);
    expect(c.charges).toBeNull();
  });

  it('previews cancellation charges only with a selection', () => {
    const { c } = create(booking());
    c.previewCharges();
    expect(bookings.cancellationCharges).not.toHaveBeenCalled();
    c.togglePassenger(0, true);
    bookings.cancellationCharges.mockReturnValue(of({ refund: 100, nested: { a: 1 }, none: null }));
    c.previewCharges();
    expect(bookings.cancellationCharges).toHaveBeenCalledWith('b1', expect.stringMatching(/^Y/));
    expect(c.charges).toEqual([{ key: 'refund', value: '100' }]);
    expect(c.busy).toBe('');
    open(c, null, booking());
    c.previewCharges();
    expect(bookings.cancellationCharges).toHaveBeenCalledTimes(1);
  });

  it('reports a charges failure', () => {
    const { c } = create(booking());
    c.togglePassenger(0, true);
    bookings.cancellationCharges.mockReturnValue(throwError(() => new Error('x')));
    c.previewCharges();
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainBookings.errors.charges');
    expect(c.busy).toBe('');
  });

  it('does not start a second action while one is running', () => {
    const { c } = create(booking());
    c.togglePassenger(0, true);
    const first = new Subject<Record<string, unknown>>();
    const second = new Subject<Record<string, unknown>>();
    bookings.cancellationCharges.mockReturnValueOnce(first).mockReturnValueOnce(second);
    c.previewCharges();
    expect(c.busy).toBe('charges');
    c.previewCharges();
    expect(first.observed).toBe(true);
    expect(second.observed).toBe(false);
  });

  it('opens the cancel confirmation only with a booking and a selection', () => {
    const { c } = create(booking());
    c.cancelBooking();
    expect(c.confirmingCancel).toBe(false);
    c.togglePassenger(0, true);
    c.pendingRefund = 'payment';
    c.cancelBooking();
    expect(c.confirmingCancel).toBe(true);
    expect(c.pendingRefund).toBeNull();
    const none = create().c;
    none.cancelBooking();
    expect(none.confirmingCancel).toBe(false);
  });

  it('cancels the booking and refreshes', () => {
    const { c, outputs } = create(booking());
    c.togglePassenger(0, true);
    c.cancelOpen = true;
    c.confirmingCancel = true;
    bookings.cancel.mockReturnValue(of({ status: 'DONE' }));
    c.runCancel('changed plans');
    expect(bookings.cancel).toHaveBeenCalledWith('b1', expect.stringMatching(/^Y/), 'changed plans');
    expect(notifier.success).toHaveBeenCalledWith('adminTrainBookings.toast.cancelled');
    expect(c.cancelOpen).toBe(false);
    expect(c.confirmingCancel).toBe(false);
    expect(outputs.changed).toHaveBeenCalledTimes(1);
    expect(bookings.byId).toHaveBeenCalledTimes(2);
  });

  it('warns when the cancellation is pending IRCTC verification', () => {
    const { c } = create(booking());
    c.togglePassenger(0, true);
    bookings.cancel.mockReturnValue(of({ status: 'PENDING_VERIFICATION' }));
    c.runCancel('why');
    expect(notifier.warning).toHaveBeenCalledWith('adminTrainBookings.toast.cancelPending');
  });

  it('refuses to cancel without a reason, selection or booking, and reports failures', () => {
    const { c } = create(booking());
    c.runCancel('reason');
    c.togglePassenger(0, true);
    c.runCancel('');
    expect(bookings.cancel).not.toHaveBeenCalled();
    bookings.cancel.mockReturnValue(throwError(() => new Error('x')));
    c.runCancel('reason');
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainBookings.errors.cancel');
    const none = create().c;
    none.runCancel('r');
    expect(bookings.cancel).toHaveBeenCalledTimes(1);
  });

  it('opens the refund confirmations and closes the cancel one', () => {
    const { c } = create(booking());
    c.confirmingCancel = true;
    c.refundCancelled();
    expect(c.pendingRefund).toBe('cancellation');
    expect(c.confirmingCancel).toBe(false);
    c.confirmingCancel = true;
    c.refundPayment();
    expect(c.pendingRefund).toBe('payment');
    expect(c.confirmingCancel).toBe(false);
  });

  it('syncs a refund, and reports failure or a missing booking', () => {
    const { c, outputs } = create(booking());
    refunds.syncOne.mockReturnValue(of({}));
    c.syncRefund();
    expect(refunds.syncOne).toHaveBeenCalledWith('b1');
    expect(notifier.success).toHaveBeenCalledWith('adminTrainBookings.toast.synced');
    expect(outputs.changed).toHaveBeenCalled();
    refunds.syncOne.mockReturnValue(throwError(() => new Error('x')));
    c.syncRefund();
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainBookings.errors.sync');
    const none = create().c;
    none.syncRefund();
    expect(refunds.syncOne).toHaveBeenCalledTimes(2);
  });

  it('reconciles now, showing the translated or raw result', () => {
    const { c } = create(booking({ bookingStatus: 'Pending' }));
    recon.retry.mockReturnValue(of({ result: 'CONFIRMED', notes: 'ok' }));
    c.reconcileNow();
    expect(recon.retry).toHaveBeenCalledWith('b1');
    expect(notifier.info).toHaveBeenLastCalledWith('adminTrainBookings.toast.reconciled');
    recon.retry.mockReturnValue(of({ result: 'ODD', notes: null }));
    c.reconcileNow();
    expect(notifier.info).toHaveBeenCalledTimes(2);
    recon.retry.mockReturnValue(throwError(() => new Error('x')));
    c.reconcileNow();
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainBookings.errors.reconcile');
    const none = create().c;
    none.reconcileNow();
    expect(recon.retry).toHaveBeenCalledTimes(3);
  });

  it('downloads the ticket and reports failures', () => {
    const { c } = create(booking());
    bookings.downloadTicket.mockReturnValue(of('ticket.pdf'));
    c.downloadTicket();
    expect(bookings.downloadTicket).toHaveBeenCalledWith('b1');
    expect(c.busy).toBe('');
    bookings.downloadTicket.mockReturnValue(throwError(() => new Error('x')));
    c.downloadTicket();
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainBookings.errors.ticket');
    const none = create().c;
    none.downloadTicket();
    expect(bookings.downloadTicket).toHaveBeenCalledTimes(2);
  });

  it('emits closed and tracks rows by index', () => {
    const { c, outputs } = create();
    c.close();
    expect(outputs.closed).toHaveBeenCalled();
    expect(c.trackByIndex(4)).toBe(4);
  });

  it('builds refund confirmation parameters with fallbacks', () => {
    const { c } = create();
    expect(c.refundParams(booking())).toMatchObject({ pnr: '1234567890', user: 'Asha' });
    expect(c.refundParams(booking({ pnr: null, userName: null, refundAmount: null }))).toMatchObject({ pnr: 'b1', user: '' });
  });

  it.each([
    ['payment' as const, 'refundPayment', { status: 'REFUNDED', message: '' }, 'success', 'adminTrainRefunds.results.REFUNDED'],
    ['cancellation' as const, 'refundCancellation', { status: 'ALREADY_REFUNDED', message: 'done before' }, 'info', 'done before'],
    ['payment' as const, 'refundPayment', { status: 'UNKNOWN', message: '' }, 'success', 'UNKNOWN'],
  ])('runs a %s refund', (mode, method, result, channel, text) => {
    const { c, outputs } = create(booking());
    (refunds as Record<string, ReturnType<typeof vi.fn>>)[method].mockReturnValue(of(partial<RefundActionResult>(result)));
    c.pendingRefund = mode;
    c.runRefund(mode);
    expect((refunds as Record<string, ReturnType<typeof vi.fn>>)[method]).toHaveBeenCalledWith('b1');
    expect((notifier as Record<string, ReturnType<typeof vi.fn>>)[channel]).toHaveBeenCalledWith(text);
    expect(c.pendingRefund).toBeNull();
    expect(outputs.changed).toHaveBeenCalled();
  });

  it('reports refund failures and ignores a refund without a booking', () => {
    const { c } = create(booking());
    refunds.refundPayment.mockReturnValue(throwError(() => new Error('x')) as Observable<RefundActionResult>);
    c.runRefund('payment');
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainBookings.errors.refund');
    create().c.runRefund('payment');
    expect(refunds.refundPayment).toHaveBeenCalledTimes(1);
  });

  it('stops listening after destroy', () => {
    const first = new Subject<TrainBooking>();
    bookings.byId.mockReturnValue(first);
    const { c, outputs } = create(booking());
    c.ngOnDestroy();
    first.next(booking());
    expect(outputs.refreshed).not.toHaveBeenCalled();
  });
});
