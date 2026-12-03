import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { TrainVikalpService } from './vikalp.service';

describe('TrainVikalpService', () => {
  let service: TrainVikalpService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainVikalpService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('requests a one-based page and returns the page view', () => {
    let total = -1;
    service.list(2, 20).subscribe((v) => (total = v.total));
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/vikalp`);
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('pageSize')).toBe('20');
    req.flush({ success: true, responseObject: { content: [{ bookingId: 1 }], totalElements: 21, totalPages: 2, size: 20, number: 2 } });
    expect(total).toBe(21);
  });

  it('propagates a failure', () => {
    let status = 0;
    service.list(1, 20).subscribe({ error: (e: { status: number }) => (status = e.status) });
    http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/vikalp`).flush({ message: 'x' }, { status: 500, statusText: 'err' });
    expect(status).toBe(500);
  });
});
