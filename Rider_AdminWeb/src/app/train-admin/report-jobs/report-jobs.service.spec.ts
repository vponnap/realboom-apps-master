import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { ReportJob } from './report-jobs.models';
import { TrainReportJobsService, isActiveJob } from './report-jobs.service';

const JOBS_URL = `${TRAIN_ADMIN_URL}/reports/jobs`;

function job(status: string, over: Partial<ReportJob> = {}): ReportJob {
  return {
    id: 7, kind: 'tdr', format: 'csv', status, from_date: '2026-09-01', to_date: '2026-09-30', grouping: 'monthly',
    requested_at: '2026-10-01T10:00:00Z', started_at: null, completed_at: null, expires_at: null,
    file_name: null, size_bytes: null, failure_reason: null, ...over,
  };
}

describe('TrainReportJobsService', () => {
  let service: TrainReportJobsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainReportJobsService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('lists the caller\'s jobs as a one-based page', () => {
    let total = -1;
    let ids: number[] = [];
    service.list(2, 20).subscribe((v) => { total = v.total; ids = v.items.map((j) => j.id); });
    const req = http.expectOne((r) => r.url === JOBS_URL);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('pageSize')).toBe('20');
    req.flush({ success: true, responseObject: { content: [job('COMPLETED')], totalElements: 21, totalPages: 2, size: 20, number: 2 } });
    expect(total).toBe(21);
    expect(ids).toEqual([7]);
  });

  it('submits a job wrapped as a request object and returns the queued job', () => {
    let result: ReportJob | undefined;
    service.submit({ kind: 'performance', format: 'json', from_date: '2026-09-01', to_date: '2026-09-30', grouping: 'daily' })
      .subscribe((j) => (result = j));
    const req = http.expectOne(JOBS_URL);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      requestObject: { kind: 'performance', format: 'json', from_date: '2026-09-01', to_date: '2026-09-30', grouping: 'daily' },
    });
    req.flush({ success: true, responseObject: job('QUEUED') }, { status: 202, statusText: 'Accepted' });
    expect(result?.status).toBe('QUEUED');
  });

  it('propagates a failed submit', () => {
    let status = 0;
    service.submit({ kind: 'tdr', format: 'csv', from_date: '2026-09-01', to_date: '2026-09-30', grouping: 'monthly' })
      .subscribe({ error: (e: { status: number }) => (status = e.status) });
    http.expectOne(JOBS_URL).flush({ message: 'too many active jobs' }, { status: 429, statusText: 'Too Many Requests' });
    expect(status).toBe(429);
  });

  it('downloads the finished file from the job\'s own URL', () => {
    service.download(job('COMPLETED', { file_name: 'tdr-2026.csv' })).subscribe();
    const req = http.expectOne(`${JOBS_URL}/7/download`);
    expect(req.request.method).toBe('GET');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['a,b']), { headers: { 'Content-Disposition': 'attachment; filename="tdr-2026.csv"' } });
  });
});

describe('isActiveJob', () => {
  it('is true only while a job is queued or running', () => {
    expect(isActiveJob(job('QUEUED'))).toBe(true);
    expect(isActiveJob(job('RUNNING'))).toBe(true);
    expect(isActiveJob(job('COMPLETED'))).toBe(false);
    expect(isActiveJob(job('FAILED'))).toBe(false);
    expect(isActiveJob(job('EXPIRED'))).toBe(false);
  });
});
