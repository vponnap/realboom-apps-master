import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../environments/environment';
import { RIDE_DISPUTES_PATH } from './ride-disputes.constants';
import { RideDisputesService } from './ride-disputes.service';

describe('RideDisputesService', () => {
  let service: RideDisputesService;
  let http: HttpTestingController;
  const url = `${environment.apiUrl}${RIDE_DISPUTES_PATH}`;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(RideDisputesService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('lists with the status and a zero-based page, and returns a one-based page view', () => {
    let result: { total: number; page: number; ids: string[] } | null = null;
    service.list('OPEN', 2, 20).subscribe((v) => (result = { total: v.total, page: v.page, ids: v.items.map((i) => i.id) }));
    const req = http.expectOne((r) => r.url === url);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('status')).toBe('OPEN');
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('20');
    req.flush({ status: true, data: { content: [{ id: 'r1' }], totalElements: 21, totalPages: 2, page: 1, size: 20 } });
    expect(result).toEqual({ total: 21, page: 2, ids: ['r1'] });
  });

  it('treats an invalid page as the first one', () => {
    service.list('RESOLVED_ADJUSTED', 0, 50).subscribe();
    const req = http.expectOne((r) => r.url === url);
    expect(req.request.params.get('page')).toBe('0');
    req.flush({ status: true, data: null });
  });

  it('patches the decision to the ride path with the body as given', () => {
    let status = '';
    service.resolve('r/1', { resolution: 'ADJUST', finalFare: { code: 'INR', value: 120.5 }, note: 'agreed' }).subscribe((r) => (status = r.disputeStatus ?? ''));
    const req = http.expectOne(`${url}/r%2F1`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ resolution: 'ADJUST', finalFare: { code: 'INR', value: 120.5 }, note: 'agreed' });
    req.flush({ status: true, data: { id: 'r/1', disputeStatus: 'RESOLVED_ADJUSTED' } });
    expect(status).toBe('RESOLVED_ADJUSTED');
  });

  it('surfaces status:false and HTTP errors as errors', () => {
    let message = '';
    service.resolve('r1', { resolution: 'ACCEPT', note: 'n' }).subscribe({ error: (e: { error: { message: string } }) => (message = e.error.message) });
    http.expectOne(`${url}/r1`).flush({ status: false, message: 'Ride has no open dispute' });
    expect(message).toBe('Ride has no open dispute');

    let httpStatus = 0;
    service.list('OPEN', 1, 20).subscribe({ error: (e: { status: number }) => (httpStatus = e.status) });
    http.expectOne((r) => r.url === url).flush({ status: false, message: 'down' }, { status: 503, statusText: 'Service Unavailable' });
    expect(httpStatus).toBe(503);
  });
});
