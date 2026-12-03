import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { TrainTdrService } from './tdr.service';

describe('TrainTdrService', () => {
  let service: TrainTdrService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainTdrService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('returns the rows of the envelope', () => {
    let ids: string[] = [];
    service.pending().subscribe((rows) => (ids = rows.map((r) => r.id)));
    http.expectOne(`${TRAIN_ADMIN_URL}/tdr`).flush({ success: true, responseObject: [{ id: 'a' }, { id: 'b' }] });
    expect(ids).toEqual(['a', 'b']);
  });

  it('returns an empty list when the payload is absent', () => {
    let rows: unknown[] | null = null;
    service.pending().subscribe((r) => (rows = r));
    http.expectOne(`${TRAIN_ADMIN_URL}/tdr`).flush({ success: true });
    expect(rows).toEqual([]);
  });

  it('requests filings one-based with the status filter', () => {
    let total = -1;
    service.filings(2, 20, 'FILED').subscribe((v) => (total = v.total));
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/tdr/filings`);
    expect(req.request.params.get('status')).toBe('FILED');
    expect(req.request.params.get('pageSize')).toBe('20');
    req.flush({ success: true, responseObject: { content: [{ id: 1 }], totalElements: 1, totalPages: 1, size: 20, number: 1 } });
    expect(total).toBe(1);
  });

  it('propagates a failure', () => {
    let status = 0;
    service.pending().subscribe({ error: (e: { status: number }) => (status = e.status) });
    http.expectOne(`${TRAIN_ADMIN_URL}/tdr`).flush({ message: 'x' }, { status: 500, statusText: 'err' });
    expect(status).toBe(500);
  });
});
