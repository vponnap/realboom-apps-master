import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { TrainIrctcAccountsService } from './irctc-accounts.service';

describe('TrainIrctcAccountsService', () => {
  let service: TrainIrctcAccountsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainIrctcAccountsService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('sends status only for a specific tab and keeps the status counts', () => {
    let counts = { All: 0, Active: 0, Deleted: 0 };
    service.list(1, 20, { status: 'Active', query: ' bob ' }).subscribe((p) => (counts = p.statusCounts));
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/irctc-accounts`);
    expect(req.request.params.get('status')).toBe('Active');
    expect(req.request.params.get('query')).toBe('bob');
    expect(req.request.params.get('page')).toBe('1');
    req.flush({ success: true, responseObject: { items: [], total: 0, page: 1, pageSize: 20, statusCounts: { All: 5, Active: 4, Deleted: 1 } } });
    expect(counts).toEqual({ All: 5, Active: 4, Deleted: 1 });
  });

  it('omits status for the All tab and defaults missing counts', () => {
    let all = -1;
    service.list(1, 20, { status: 'All', query: '' }).subscribe((p) => (all = p.statusCounts.All));
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/irctc-accounts`);
    expect(req.request.params.has('status')).toBe(false);
    req.flush({ success: true, responseObject: { items: [{ id: 1 }], total: 1, page: 1, pageSize: 20 } });
    expect(all).toBe(0);
  });

  it('falls back to the requested page and empty values when the body is empty', () => {
    let page: { items: unknown[]; total: number; page: number; pageSize: number; statusCounts: { All: number } } | null = null;
    service.list(3, 50, { status: 'All', query: '' }).subscribe((p) => (page = p));
    http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/irctc-accounts`).flush({ success: true, responseObject: null });
    expect(page).toMatchObject({ items: [], total: 0, page: 3, pageSize: 50, statusCounts: { All: 0 } });
  });

  it('propagates server errors', () => {
    let status = 0;
    service.list(1, 20, { status: 'All', query: '' }).subscribe({ error: (e: { status: number }) => (status = e.status) });
    http.expectOne((r) => r.url.endsWith('/irctc-accounts')).flush({}, { status: 503, statusText: 'Unavailable' });
    expect(status).toBe(503);
  });
});
