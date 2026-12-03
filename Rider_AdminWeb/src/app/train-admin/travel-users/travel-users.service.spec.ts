import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { TrainTravelUsersService } from './travel-users.service';

describe('TrainTravelUsersService', () => {
  let service: TrainTravelUsersService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainTravelUsersService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('sends one-based page, pageSize, gender and trimmed query, and returns a PageView', () => {
    let total = 0;
    let page = 0;
    service.list(2, 20, { gender: 'Female', query: '  asha ' }).subscribe((v) => {
      total = v.total;
      page = v.page;
    });
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/travel-users`);
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('pageSize')).toBe('20');
    expect(req.request.params.get('gender')).toBe('Female');
    expect(req.request.params.get('query')).toBe('asha');
    req.flush({ success: true, responseObject: { items: [{ id: 1 }], total: 41, page: 2, pageSize: 20 } });
    expect(total).toBe(41);
    expect(page).toBe(2);
  });

  it('omits blank filters', () => {
    service.list(1, 10, { gender: '', query: ' ' }).subscribe();
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/travel-users`);
    expect(req.request.params.has('gender')).toBe(false);
    expect(req.request.params.has('query')).toBe(false);
    req.flush({ success: true, responseObject: { items: [], total: 0, page: 1, pageSize: 10 } });
  });

  it('propagates a 403', () => {
    let status = 0;
    service.list(1, 10, { gender: '', query: '' }).subscribe({ error: (e: { status: number }) => (status = e.status) });
    http.expectOne((r) => r.url.endsWith('/travel-users')).flush({ message: 'no' }, { status: 403, statusText: 'Forbidden' });
    expect(status).toBe(403);
  });
});
