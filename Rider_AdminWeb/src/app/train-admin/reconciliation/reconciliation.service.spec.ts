import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { TrainReconciliationService, intervalSeconds, toQueuePage } from './reconciliation.service';

const RECON = `${TRAIN_ADMIN_URL}/reconciliation`;

describe('reconciliation helpers', () => {
  it('rounds the interval up to whole seconds, never below one', () => {
    expect(intervalSeconds(30000)).toBe(30);
    expect(intervalSeconds(1500)).toBe(2);
    expect(intervalSeconds(0)).toBe(1);
    expect(intervalSeconds(Number.NaN)).toBe(1);
  });

  it('turns the zero-based Spring page into a one-based page', () => {
    expect(toQueuePage({ content: [], totalElements: 120, totalPages: 3, size: 50, number: 2 }, 50)).toMatchObject({ page: 3, total: 120, pageSize: 50 });
    expect(toQueuePage(null, 50)).toEqual({ items: [], total: 0, page: 1, pageSize: 50 });
  });
});

describe('TrainReconciliationService', () => {
  let service: TrainReconciliationService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainReconciliationService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('queries the queue zero-based with `size` clamped to 200', async () => {
    const result = new Promise((resolve) => service.queue('PENDING', 3, 500).subscribe(resolve));
    const req = http.expectOne((r) => r.url === `${RECON}/queue`);
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('200');
    expect(req.request.params.get('status')).toBe('PENDING');
    req.flush({ success: true, responseObject: { content: [{ bookingId: 1 }], totalElements: 401, totalPages: 3, size: 200, number: 2 } });
    expect(await result).toMatchObject({ page: 3, total: 401, pageSize: 200, items: [{ bookingId: 1 }] });
  });

  it('posts retry, start and stop without bodies', async () => {
    const retry = new Promise((resolve) => service.retry(42).subscribe(resolve));
    const r = http.expectOne(`${RECON}/42/retry`);
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toBeNull();
    r.flush({ success: true, responseObject: { bookingId: 42, result: 'CONFIRMED', notes: 'ok' } });
    expect(await retry).toMatchObject({ result: 'CONFIRMED' });

    const stop = new Promise((resolve) => service.stop().subscribe(resolve));
    http.expectOne(`${RECON}/stop`).flush({ success: true, responseObject: { message: 'paused', running: false } });
    expect(await stop).toEqual({ message: 'paused', running: false });

    const start = new Promise((resolve) => service.start().subscribe(resolve));
    http.expectOne(`${RECON}/start`).flush({ success: true, responseObject: { message: 'resumed', running: true } });
    expect(await start).toMatchObject({ running: true });
  });

  it('maps empty lists to arrays', async () => {
    const pending = new Promise((resolve) => service.pending().subscribe(resolve));
    http.expectOne(`${RECON}/pending`).flush({ success: true, responseObject: null });
    expect(await pending).toEqual([]);
    const unverified = new Promise((resolve) => service.unverified().subscribe(resolve));
    http.expectOne(`${RECON}/unverified-payments`).flush({ success: true, responseObject: [{ bookingId: 1 }] });
    expect(await unverified).toHaveLength(1);
  });
});
