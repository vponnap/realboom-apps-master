import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { BookingFilter, TrainBooking } from './bookings.models';
import { EMPTY_BOOKING_FILTER } from './bookings.constants';
import {
  TrainBookingsService,
  bookingActionState,
  bookingFilterParams,
  bookingTimeline,
  buildPassengerToken,
  chargeEntries,
  fareRows,
  formatTrainMoney,
  isCancelPending,
  toBookingListView,
} from './bookings.service';

const BOOKINGS = `${TRAIN_ADMIN_URL}/bookings`;

function booking(over: Partial<TrainBooking> = {}): TrainBooking {
  return {
    id: '7', pnr: '1234567890', userName: 'Asha', userPhone: '9999900000', userId: 'u1', trainNumber: '12627', trainName: 'Karnataka Exp',
    journeyDate: '2026-11-01', from: 'SBC', fromName: 'Bengaluru', to: 'NDLS', toName: 'New Delhi', travelClass: '3A',
    passengers: [{ name: 'A', age: 30, gender: 'F', berth: 'LB', seat: 'B1/12', status: 'CNF', idType: '', idNumber: '' }],
    amount: { code: 'INR', value: 1500 }, fare: null, priceBreakdown: null, paymentStatus: 'Paid', paymentMethod: 'UPI', transactionId: 't', razorpayOrderId: null,
    razorpayPaymentId: null, razorpayRefundId: null, refundEligible: false, refundAmount: null, refundedAt: null, failureReason: null,
    bookingStatus: 'Confirmed', bookingDate: '2026-10-01T10:00:00Z', irctcUser: 'u', irctcTxnId: 'x', boardingPoint: 'SBC', distance: 2000,
    quota: 'GN', refundStatus: 'NONE', refundedAmount: null, refundFlaggedAt: null, ...over,
  };
}

describe('bookings pure helpers', () => {
  it('builds filter params and drops All/blank values', () => {
    const f: BookingFilter = { ...EMPTY_BOOKING_FILTER, status: 'All', query: ' abc ', travelClass: '3A', paymentStatus: 'All', fromDate: '2026-10-01' };
    expect(bookingFilterParams(f)).toEqual({
      status: undefined, query: 'abc', fromDate: '2026-10-01', toDate: '', travelClass: '3A', paymentStatus: undefined,
    });
    expect(bookingFilterParams({ ...f, status: 'Failed', paymentStatus: 'Paid' })).toMatchObject({ status: 'Failed', paymentStatus: 'Paid' });
  });

  it('maps the list answer and fills missing counts with zero', () => {
    const view = toBookingListView({ items: [booking()], total: 25, page: 2, pageSize: 10, statusCounts: { All: 25, Failed: 3 } }, 1, 10);
    expect(view).toMatchObject({ total: 25, page: 2, pageSize: 10, totalPages: 3 });
    expect(view.statusCounts).toEqual({ All: 25, Confirmed: 0, Pending: 0, Failed: 3, Cancelled: 0 });
    const empty = toBookingListView(null, 3, 20);
    expect(empty).toMatchObject({ items: [], total: 0, page: 3, pageSize: 20, totalPages: 1 });
  });

  it('builds a six-flag passenger token', () => {
    expect(buildPassengerToken([true, false, true])).toBe('YNYNNN');
    expect(buildPassengerToken([])).toBe('NNNNNN');
  });

  it('decides actions from booking state', () => {
    expect(bookingActionState(booking())).toMatchObject({ cancel: true, ticket: true, reconcile: false, refundCancelled: false });
    expect(bookingActionState(booking({ bookingStatus: 'Cancelled', refundStatus: 'NONE' })).refundCancelled).toBe(true);
    expect(bookingActionState(booking({ bookingStatus: 'Cancelled', refundStatus: 'REFUNDED' })).refundCancelled).toBe(false);
    expect(bookingActionState(booking({ bookingStatus: 'Failed', paymentStatus: 'Paid' })).refundPayment).toBe(true);
    expect(bookingActionState(booking({ bookingStatus: 'Failed', paymentStatus: 'Failed' })).refundPayment).toBe(false);
    expect(bookingActionState(booking({ bookingStatus: 'Pending', pnr: null })).reconcile).toBe(true);
    expect(bookingActionState(booking({ refundStatus: 'PROCESSING' })).syncRefund).toBe(true);
    expect(bookingActionState(booking({ pnr: null })).cancel).toBe(false);
  });

  it('hides total-like fare rows, keeps sub items', () => {
    const rows = fareRows([
      { label: 'Ticket Fare', price: { code: 'INR', value: 1000 }, subItem: false },
      { label: 'GST', price: { code: 'INR', value: 50 }, subItem: true },
      { label: 'Net Payable Amount', price: { code: 'INR', value: 1050 }, subItem: false },
      { label: 'Total', price: { code: 'INR', value: 1050 }, subItem: null },
    ]);
    expect(rows.map((r) => r.label)).toEqual(['Ticket Fare', 'GST']);
    expect(fareRows(null)).toEqual([]);
  });

  it('orders the timeline and skips missing dates', () => {
    const t = bookingTimeline(booking({ refundedAt: '2026-10-05T00:00:00Z', refundFlaggedAt: '2026-10-03T00:00:00Z' }));
    expect(t.map((e) => e.labelKey)).toEqual([
      'adminTrainBookings.timeline.booked',
      'adminTrainBookings.timeline.refundFlagged',
      'adminTrainBookings.timeline.refunded',
    ]);
    expect(bookingTimeline(booking({ bookingDate: null }))).toEqual([]);
  });

  it('formats a { code, value } amount and still reads a legacy number or numeric text as INR', () => {
    expect(formatTrainMoney({ code: 'INR', value: 1500 })).toBe('₹1,500.00');
    expect(formatTrainMoney({ code: 'USD', value: 12.5 }, 'en-US')).toBe('$12.50');
    expect(formatTrainMoney(1500)).toBe('₹1,500.00');
    expect(formatTrainMoney('10.00')).toBe('₹10.00');
    expect(formatTrainMoney(null)).toBe('');
    expect(formatTrainMoney({ code: 'INR', value: null })).toBe('');
  });

  it('keeps only scalar charge entries and detects a pending cancel', () => {
    expect(chargeEntries({ a: 1, b: 'x', c: null, d: { z: 1 }, e: [1] })).toEqual([{ key: 'a', value: '1' }, { key: 'b', value: 'x' }]);
    expect(chargeEntries(null)).toEqual([]);
    expect(chargeEntries({ refund: { code: 'INR', value: 120 } })).toEqual([{ key: 'refund', value: formatTrainMoney({ code: 'INR', value: 120 }) }]);
    expect(isCancelPending({ status: 'PENDING_VERIFICATION' })).toBe(true);
    expect(isCancelPending({ status: 'x' })).toBe(false);
    expect(isCancelPending(null)).toBe(false);
  });
});

describe('TrainBookingsService', () => {
  let service: TrainBookingsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainBookingsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists with one-based page, pageSize and only the set filters', async () => {
    const result = new Promise((resolve) => service.list(2, 20, { ...EMPTY_BOOKING_FILTER, status: 'Pending', paymentStatus: 'Paid', query: 'x' }).subscribe(resolve));
    const req = http.expectOne((r) => r.url === BOOKINGS);
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('pageSize')).toBe('20');
    expect(req.request.params.get('status')).toBe('Pending');
    expect(req.request.params.get('paymentStatus')).toBe('Paid');
    expect(req.request.params.get('query')).toBe('x');
    expect(req.request.params.has('travelClass')).toBe(false);
    req.flush({ success: true, responseObject: { items: [booking()], total: 1, page: 2, pageSize: 20, statusCounts: { All: 1, Confirmed: 1, Pending: 0, Failed: 0, Cancelled: 0 } } });
    expect(await result).toMatchObject({ total: 1, statusCounts: { Confirmed: 1 } });
  });

  it('surfaces success:false as an UnwrappedError', async () => {
    const result = new Promise<UnwrappedError>((resolve) => service.byId(9).subscribe({ error: resolve }));
    http.expectOne(`${BOOKINGS}/9`).flush({ success: false, message: 'Booking not found' }, { status: 404, statusText: 'Not Found' });
    expect(await result).toMatchObject({ status: 404, message: 'Booking not found' });
  });

  it('posts cancel with the wrapped body and trimmed reason', async () => {
    const result = new Promise((resolve) => service.cancel(7, 'YNNNNN', '  called  ').subscribe(resolve));
    const req = http.expectOne(`${BOOKINGS}/7/cancel`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ requestObject: { psgnToken: 'YNNNNN', reason: 'called' } });
    req.flush({ success: true, responseObject: { status: 'PENDING_VERIFICATION' } }, { status: 202, statusText: 'Accepted' });
    expect(isCancelPending((await result) as Record<string, unknown>)).toBe(true);
  });

  it('previews charges with only the token', async () => {
    const result = new Promise((resolve) => service.cancellationCharges(7, 'YNNNNN').subscribe(resolve));
    const req = http.expectOne(`${BOOKINGS}/7/cancellation-charges`);
    expect(req.request.body).toEqual({ requestObject: { psgnToken: 'YNNNNN' } });
    req.flush({ success: true, responseObject: { cancellationCharges: 120 } });
    expect(await result).toEqual({ cancellationCharges: 120 });
  });

  it('requests the export as a blob with the filters', () => {
    URL.createObjectURL = () => 'blob:x';
    URL.revokeObjectURL = () => undefined;
    service.exportCsv({ ...EMPTY_BOOKING_FILTER, status: 'Failed', travelClass: 'SL' }).subscribe();
    const req = http.expectOne((r) => r.url === `${BOOKINGS}/export`);
    expect(req.request.responseType).toBe('blob');
    expect(req.request.params.get('status')).toBe('Failed');
    expect(req.request.params.get('travelClass')).toBe('SL');
    req.flush(new Blob(['a']), { headers: { 'Content-Disposition': 'attachment; filename="bookings-2026-10-06.csv"' } });
  });
});
