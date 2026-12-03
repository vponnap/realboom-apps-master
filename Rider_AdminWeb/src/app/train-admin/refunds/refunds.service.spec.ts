import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { TrainBooking } from '../bookings/bookings.models';
import { TrainRefundsService, matchesRefundQuery } from './refunds.service';

const REFUNDS = `${TRAIN_ADMIN_URL}/refunds`;

function row(over: Partial<TrainBooking> = {}): TrainBooking {
  return { id: '5', pnr: 'ABC123', userName: 'Ravi Kumar', userPhone: '98450', amount: { code: 'INR', value: 100 }, ...over } as TrainBooking;
}

describe('matchesRefundQuery', () => {
  it('matches PNR, id, name and phone case-insensitively; blank matches all', () => {
    expect(matchesRefundQuery(row(), 'abc')).toBe(true);
    expect(matchesRefundQuery(row(), 'RAVI')).toBe(true);
    expect(matchesRefundQuery(row(), '9845')).toBe(true);
    expect(matchesRefundQuery(row(), '5')).toBe(true);
    expect(matchesRefundQuery(row(), 'zzz')).toBe(false);
    expect(matchesRefundQuery(row({ pnr: null, userName: null }), '  ')).toBe(true);
  });
});

describe('TrainRefundsService', () => {
  let service: TrainRefundsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainRefundsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists with refundStatus and flagged only when set', async () => {
    const result = new Promise((resolve) => service.list({ refundStatus: 'PENDING', flagged: true }).subscribe(resolve));
    const req = http.expectOne((r) => r.url === REFUNDS);
    expect(req.request.params.get('refundStatus')).toBe('PENDING');
    expect(req.request.params.get('flagged')).toBe('true');
    req.flush({ success: true, responseObject: [row()] });
    expect(await result).toHaveLength(1);

    const second = new Promise((resolve) => service.list({ refundStatus: '', flagged: false }).subscribe(resolve));
    const req2 = http.expectOne((r) => r.url === REFUNDS);
    expect(req2.request.params.keys()).toEqual([]);
    req2.flush({ success: true, responseObject: null });
    expect(await second).toEqual([]);
  });

  it('posts refund actions without a body and returns the payload', async () => {
    const cancellation = new Promise((resolve) => service.refundCancellation(5).subscribe(resolve));
    const r1 = http.expectOne(`${REFUNDS}/5/cancellation-refund`);
    expect(r1.request.method).toBe('POST');
    expect(r1.request.body).toBeNull();
    r1.flush({ success: true, responseObject: { bookingId: 5, status: 'REFUNDED', refundAmount: { code: 'INR', value: 90 }, totalRefunded: { code: 'INR', value: 90 } } });
    expect(await cancellation).toMatchObject({ status: 'REFUNDED' });

    const payment = new Promise((resolve) => service.refundPayment(6).subscribe(resolve));
    http.expectOne(`${REFUNDS}/6`).flush({ success: true, responseObject: { bookingId: 6, status: 'ALREADY_REFUNDED' } });
    expect(await payment).toMatchObject({ status: 'ALREADY_REFUNDED' });

    const sync = new Promise((resolve) => service.syncAll().subscribe(resolve));
    http.expectOne(`${REFUNDS}/sync`).flush({ success: true, responseObject: { updated: 3 } });
    expect(await sync).toEqual({ updated: 3 });
  });

  it('reports a business error from a refund call', async () => {
    const result = new Promise<UnwrappedError>((resolve) => service.refundPayment(1).subscribe({ error: resolve }));
    http.expectOne(`${REFUNDS}/1`).flush({ success: false, message: 'Payment not captured' }, { status: 422, statusText: 'Unprocessable' });
    expect(await result).toMatchObject({ status: 422, message: 'Payment not captured' });
  });

  it('loads the stuck list', async () => {
    const result = new Promise((resolve) => service.stuck().subscribe(resolve));
    http.expectOne(`${REFUNDS}/stuck`).flush({ success: true, responseObject: [row(), row({ id: '6' })] });
    expect(await result).toHaveLength(2);
  });
});
