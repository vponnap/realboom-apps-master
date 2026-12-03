import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { ReportQuery } from './reports.models';
import { TrainReportsService } from './reports.service';
import { barPercent, defaultRange, isValidRange, toIsoDate, toParams } from './reports.utils';

const Q: ReportQuery = { from: '2026-01-01', to: '2026-01-31', grouping: 'daily' };

describe('TrainReportsService', () => {
  let service: TrainReportsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainReportsService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('sends from_date, to_date and grouping to the TDR report', () => {
    service.tdr(Q).subscribe();
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/reports/tdr`);
    expect(req.request.params.get('from_date')).toBe('2026-01-01');
    expect(req.request.params.get('to_date')).toBe('2026-01-31');
    expect(req.request.params.get('grouping')).toBe('daily');
    expect(req.request.params.has('format')).toBe(false);
    req.flush({ success: true, responseObject: {} });
  });

  it('calls performance and class distribution on their own paths', () => {
    service.performance(Q).subscribe();
    http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/reports/performance`).flush({ success: true, responseObject: {} });
    service.classDistribution(Q).subscribe();
    http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/reports/train-class-distribution`).flush({ success: true, responseObject: {} });
  });

  it('requests format=csv as a blob for downloads', () => {
    const anchor = { click: vi.fn(), remove: vi.fn(), style: {}, href: '', download: '', rel: '' };
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:x');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    vi.spyOn(document, 'createElement').mockImplementation(() => anchor as unknown as HTMLAnchorElement);
    vi.spyOn(document.body, 'appendChild').mockImplementation((n) => n);
    vi.spyOn(document.body, 'removeChild').mockImplementation((n) => n);
    let name = '';
    service.downloadCsv('tdr', Q).subscribe((n) => (name = n));
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/reports/tdr`);
    expect(req.request.params.get('format')).toBe('csv');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['a,b']), { headers: { 'Content-Disposition': 'attachment; filename="tdr-report-2026.csv"' } });
    expect(name).toBe('tdr-report-2026.csv');
  });

  it('parses a JSON error body of a failed CSV download', async () => {
    const result = new Promise<UnwrappedError>((resolve) => service.downloadCsv('performance', Q).subscribe({ error: resolve }));
    http
      .expectOne((r) => r.url.endsWith('/reports/performance'))
      .flush(new Blob([JSON.stringify({ success: false, message: 'bad range' })]), { status: 400, statusText: 'Bad Request' });
    const err = await result;
    expect(err.status).toBe(400);
    expect(err.message).toBe('bad range');
  });
});

describe('report utils', () => {
  it('defaults to the last 30 days ending today', () => {
    const r = defaultRange(new Date(2026, 2, 31));
    expect(r).toEqual({ from: '2026-03-01', to: '2026-03-31' });
  });

  it('formats local dates with zero padding', () => {
    expect(toIsoDate(new Date(2026, 0, 5))).toBe('2026-01-05');
  });

  it('validates the range order', () => {
    expect(isValidRange('2026-01-02', '2026-01-01')).toBe(false);
    expect(isValidRange('', '2026-01-01')).toBe(false);
    expect(isValidRange('2026-01-01', '2026-01-01')).toBe(true);
  });

  it('builds params with an optional format', () => {
    expect(toParams(Q)).toEqual({ from_date: '2026-01-01', to_date: '2026-01-31', grouping: 'daily' });
    expect(toParams(Q, 'csv')['format']).toBe('csv');
  });

  it('scales bars', () => {
    expect(barPercent(0, 10)).toBe(0);
    expect(barPercent(1, 1000)).toBe(2);
    expect(barPercent(5, 10)).toBe(50);
  });
});
