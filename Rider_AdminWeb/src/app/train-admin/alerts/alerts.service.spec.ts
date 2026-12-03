import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { TrainAlertsService } from './alerts.service';

describe('TrainAlertsService', () => {
  let service: TrainAlertsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainAlertsService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('returns the alerts of the envelope', () => {
    let ids: string[] = [];
    service.list().subscribe((rows) => (ids = rows.map((r) => r.id)));
    http.expectOne(`${TRAIN_ADMIN_URL}/alerts`).flush({ success: true, responseObject: [{ id: 'REFUND_FAILED:1' }] });
    expect(ids).toEqual(['REFUND_FAILED:1']);
  });

  it('returns an empty list when the payload is absent', () => {
    let rows: unknown[] | null = null;
    service.list().subscribe((r) => (rows = r));
    http.expectOne(`${TRAIN_ADMIN_URL}/alerts`).flush({ success: true });
    expect(rows).toEqual([]);
  });

  it('propagates a failure', () => {
    let status = 0;
    service.list().subscribe({ error: (e: { status: number }) => (status = e.status) });
    http.expectOne(`${TRAIN_ADMIN_URL}/alerts`).flush({ message: 'x' }, { status: 500, statusText: 'err' });
    expect(status).toBe(500);
  });
});
