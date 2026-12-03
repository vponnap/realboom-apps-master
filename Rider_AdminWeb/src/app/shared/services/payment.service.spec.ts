import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { PaymentService, PaymentTransaction } from './payment.service';

describe('PaymentService', () => {
  let service: PaymentService;
  let http: HttpTestingController;
  const base = environment.paymentApiUrl;
  const txn = { id: 't1' } as PaymentTransaction;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(PaymentService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('reads the dashboard summary from a { data } envelope', () => {
    let total = -1;
    service.getDashboardSummary().subscribe((s) => (total = s.totalTransactions));
    http.expectOne(`${base}/dashboard/summary`).flush({ status: true, data: { totalTransactions: 7 } });
    expect(total).toBe(7);
  });

  it('posts the filters with defaults and only the set ones', () => {
    service.getTransactions().subscribe();
    const first = http.expectOne(`${base}/getall`);
    expect(first.request.body).toEqual({ page: 0, size: 20 });
    expect(first.request.headers.get('Content-Type')).toBe('application/json');
    first.flush({ data: { content: [] } });

    service.getTransactions({ page: 2, size: 5, status: 'FAILED', gateway: 'RAZORPAY', userId: 'u', fromDate: 'f', toDate: 't' }).subscribe();
    const second = http.expectOne(`${base}/getall`);
    expect(second.request.body).toEqual({ page: 2, size: 5, status: 'FAILED', gateway: 'RAZORPAY', userId: 'u', fromDate: 'f', toDate: 't' });
    second.flush({ object: { content: [] } });
  });

  it('reads a transaction by id and unwraps data, object or a bare body', () => {
    const results: PaymentTransaction[] = [];
    service.getTransaction('t1').subscribe((t) => results.push(t));
    const req = http.expectOne((r) => r.url === `${base}/inq`);
    expect(req.request.params.get('id')).toBe('t1');
    req.flush({ object: txn });
    service.getTransaction('t1').subscribe((t) => results.push(t));
    http.expectOne((r) => r.url === `${base}/inq`).flush(txn);
    expect(results).toEqual([txn, txn]);
  });

  it('reads state transitions with an encoded id, defaulting to none', () => {
    const results: unknown[] = [];
    service.getStateTransitions('a/b').subscribe((t) => results.push(t));
    http.expectOne(`${base}/transitions/a%2Fb`).flush({ data: [{ toState: 'PAID' }] });
    service.getStateTransitions('x').subscribe((t) => results.push(t));
    http.expectOne(`${base}/transitions/x`).flush(null);
    expect(results[0]).toEqual([{ toState: 'PAID' }]);
    expect(results[1]).toEqual([]);
  });

  it('checks the live status of a payment', () => {
    let out: PaymentTransaction | null = null;
    service.checkStatus('p1').subscribe((t) => (out = t));
    const req = http.expectOne(`${base}/check-status`);
    expect(req.request.body).toEqual({ paymentId: 'p1' });
    req.flush({ data: txn });
    expect(out).toEqual(txn);
  });

  it('refunds with a default reason and only a positive amount', () => {
    service.refund('t1').subscribe();
    const plain = http.expectOne(`${base}/refund`);
    expect(plain.request.body).toEqual({ transactionId: 't1', reason: 'Admin refund' });
    plain.flush({ data: txn });

    service.refund('t1', { code: 'INR', value: 0 }, 'zero').subscribe();
    const zero = http.expectOne(`${base}/refund`);
    expect(zero.request.body).toEqual({ transactionId: 't1', reason: 'zero' });
    zero.flush({ data: txn });

    service.refund('t1', { code: 'INR', value: 50 }, 'partial').subscribe();
    const partial = http.expectOne(`${base}/refund`);
    expect(partial.request.body).toEqual({ transactionId: 't1', reason: 'partial', amount: { code: 'INR', value: 50 } });
    partial.flush({ data: txn });
  });

  it('settles with the reference and optional remarks', () => {
    service.settle('t1', 'REF').subscribe();
    const a = http.expectOne(`${base}/settlement`);
    expect(a.request.body).toEqual({ transactionId: 't1', settlementReference: 'REF', remarks: '' });
    a.flush({ data: txn });
    service.settle('t1', 'REF', 'ok').subscribe();
    const b = http.expectOne(`${base}/settlement`);
    expect(b.request.body.remarks).toBe('ok');
    b.flush({ data: txn });
  });

  it('creates a payment with the admin defaults, which the request may override', () => {
    const request = { customerName: 'A', customerMobileNo: '9', customerEmailId: 'a@b.c', amount: { code: 'INR', value: 10 }, orderId: 'o1' };
    service.createPayment(request).subscribe();
    const a = http.expectOne(`${base}/create-payment`);
    expect(a.request.body).toEqual({ gateway: 'RAZORPAY', applicationId: 'rider_ADMIN', ...request });
    a.flush({ data: { paymentId: 'p' } });

    service.createPayment({ ...request, gateway: 'PAYU', amount: { code: 'USD', value: 10 } }).subscribe();
    const b = http.expectOne(`${base}/create-payment`);
    expect(b.request.body.gateway).toBe('PAYU');
    expect(b.request.body.amount).toEqual({ code: 'USD', value: 10 });
    expect(b.request.body.currency).toBeUndefined();
    b.flush({ data: { paymentId: 'p' } });
  });
});
