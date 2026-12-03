import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { Observable, Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { PageView } from '../../shared/models/api-envelopes.models';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { REPORT_JOB_POLL_MS } from './report-jobs.constants';
import { ReportJob } from './report-jobs.models';
import { TrainAdminReportJobs } from './report-jobs';
import { TrainReportJobsService } from './report-jobs.service';

function job(id: number, status: string, over: Partial<ReportJob> = {}): ReportJob {
  return {
    id, kind: 'tdr', format: 'csv', status, from_date: '2026-09-01', to_date: '2026-09-30', grouping: 'monthly',
    requested_at: '2026-10-01T10:00:00Z', started_at: null, completed_at: null, expires_at: null,
    file_name: null, size_bytes: null, failure_reason: null, ...over,
  };
}

function view(items: ReportJob[]): PageView<ReportJob> {
  return { items, total: items.length, page: 1, pageSize: 20, totalPages: 1 };
}

describe('TrainAdminReportJobs', () => {
  let service: { list: ReturnType<typeof vi.fn>; submit: ReturnType<typeof vi.fn>; download: ReturnType<typeof vi.fn> };
  let errors: { messageFor: ReturnType<typeof vi.fn>; notify: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    vi.useFakeTimers();
    service = { list: vi.fn(), submit: vi.fn(), download: vi.fn() };
    errors = { messageFor: vi.fn(() => 'load failed'), notify: vi.fn() };
    notifier = { success: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainReportJobsService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
      ],
    });
  });

  afterEach(() => vi.useRealTimers());

  function create(): TrainAdminReportJobs {
    return TestBed.runInInjectionContext(() => new TrainAdminReportJobs());
  }

  it('loads the first page on start', () => {
    service.list.mockReturnValue(of(view([job(1, 'COMPLETED')])));

    const c = create();
    c.ngOnInit();

    expect(service.list).toHaveBeenCalledWith(1, 20);
    expect(c.rows).toHaveLength(1);
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('shows a load failure and does not poll', () => {
    service.list.mockReturnValue(throwError(() => new Error('down')));

    const c = create();
    c.ngOnInit();
    vi.advanceTimersByTime(REPORT_JOB_POLL_MS * 3);

    expect(c.errorMessage).toBe('load failed');
    expect(service.list).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('refreshes by itself while a job is queued or running, and stops once none is', () => {
    service.list
      .mockReturnValueOnce(of(view([job(1, 'QUEUED')])))
      .mockReturnValueOnce(of(view([job(1, 'RUNNING')])))
      .mockReturnValue(of(view([job(1, 'COMPLETED', { file_name: 'tdr.csv' })])));

    const c = create();
    c.ngOnInit();
    expect(service.list).toHaveBeenCalledTimes(1);

    vi.advanceTimersByTime(REPORT_JOB_POLL_MS);
    expect(service.list).toHaveBeenCalledTimes(2);

    vi.advanceTimersByTime(REPORT_JOB_POLL_MS);
    expect(service.list).toHaveBeenCalledTimes(3);
    expect(c.rows[0].status).toBe('COMPLETED');

    vi.advanceTimersByTime(REPORT_JOB_POLL_MS * 5);
    expect(service.list).toHaveBeenCalledTimes(3);
    c.ngOnDestroy();
  });

  it('stops polling when the screen is closed', () => {
    service.list.mockReturnValue(of(view([job(1, 'RUNNING')])));

    const c = create();
    c.ngOnInit();
    c.ngOnDestroy();
    vi.advanceTimersByTime(REPORT_JOB_POLL_MS * 5);

    expect(service.list).toHaveBeenCalledTimes(1);
  });

  it('refuses a date range that ends before it starts and sends nothing', () => {
    service.list.mockReturnValue(of(view([])));
    const c = create();
    c.ngOnInit();
    c.form.patchValue({ from: '2026-09-30', to: '2026-09-01' });

    c.submit();

    expect(c.rangeInvalid).toBe(true);
    expect(service.submit).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('submits the chosen report, tells the user, and shows the newest jobs', () => {
    service.list.mockReturnValue(of(view([])));
    service.submit.mockReturnValue(of(job(9, 'QUEUED')));
    const c = create();
    c.ngOnInit();
    c.page = 3;
    c.form.patchValue({ kind: 'performance', format: 'json', from: '2026-09-01', to: '2026-09-30', grouping: 'daily' });

    c.submit();

    expect(service.submit).toHaveBeenCalledWith({
      kind: 'performance', format: 'json', from_date: '2026-09-01', to_date: '2026-09-30', grouping: 'daily',
    });
    expect(notifier.success).toHaveBeenCalledTimes(1);
    expect(c.page).toBe(1);
    expect(service.list).toHaveBeenLastCalledWith(1, 20);
    expect(c.submitting).toBe(false);
    c.ngOnDestroy();
  });

  it('reports a failed submit without reloading', () => {
    service.list.mockReturnValue(of(view([])));
    service.submit.mockReturnValue(throwError(() => new Error('429')));
    const c = create();
    c.ngOnInit();
    service.list.mockClear();

    c.submit();

    expect(errors.notify).toHaveBeenCalledTimes(1);
    expect(service.list).not.toHaveBeenCalled();
    expect(c.submitting).toBe(false);
    c.ngOnDestroy();
  });

  it('allows a download only for a finished job that has a file', () => {
    const c = create();

    expect(c.canDownload(job(1, 'COMPLETED', { file_name: 'tdr.csv' }))).toBe(true);
    expect(c.canDownload(job(2, 'COMPLETED'))).toBe(false);
    expect(c.canDownload(job(3, 'RUNNING', { file_name: 'x.csv' }))).toBe(false);
    expect(c.canDownload(job(4, 'EXPIRED', { file_name: 'x.csv' }))).toBe(false);
    c.ngOnDestroy();
  });

  it('marks a job as downloading, then clears it; a failed download is reported', () => {
    service.list.mockReturnValue(of(view([])));
    const c = create();
    const done = of('tdr.csv') as Observable<string>;
    service.download.mockReturnValueOnce(done).mockReturnValueOnce(throwError(() => new Error('gone')));

    c.download(job(5, 'COMPLETED', { file_name: 'tdr.csv' }));
    expect(c.downloadingId).toBeNull();

    c.download(job(6, 'COMPLETED', { file_name: 'x.csv' }));
    expect(errors.notify).toHaveBeenCalledTimes(1);
    expect(c.downloadingId).toBeNull();
    c.ngOnDestroy();
  });

  it('does not submit an invalid form', () => {
    const c = create();
    c.form.patchValue({ from: '' });
    c.submit();
    expect(service.submit).not.toHaveBeenCalled();
    expect(c.form.touched).toBe(true);
    c.ngOnDestroy();
  });

  it('pages and resizes by reloading', () => {
    service.list.mockReturnValue(of(view([])));
    const c = create();
    c.ngOnInit();
    c.onPage(3);
    expect(service.list).toHaveBeenLastCalledWith(3, 20);
    c.onPageSize(50);
    expect(c.page).toBe(1);
    expect(service.list).toHaveBeenLastCalledWith(1, 50);
    c.ngOnDestroy();
  });

  it('knows whether more exports exist beyond the page', () => {
    const c = create();
    c.total = 100;
    c.page = 1;
    c.pageSize = 20;
    expect(c.hasMore).toBe(true);
    c.page = 5;
    expect(c.hasMore).toBe(false);
    c.ngOnDestroy();
  });

  it('a silent reload keeps the loading flag off, and a newer load supersedes an older one', () => {
    const first = new Subject<PageView<ReportJob>>();
    service.list.mockReturnValueOnce(first).mockReturnValue(of(view([job(2, 'COMPLETED')])));
    const c = create();
    c.ngOnInit();
    expect(c.loading).toBe(true);
    c.loading = false;
    c.load(true);
    expect(c.loading).toBe(false);
    first.next(view([job(1, 'COMPLETED')]));
    expect(c.rows.map((r) => r.id)).toEqual([2]);
    c.ngOnDestroy();
  });

  it('labels kinds, groupings, statuses and tones with fallbacks', () => {
    const c = create();
    expect(c.kindLabel('tdr')).not.toBe('');
    expect(c.kindLabel('nope')).toBe('');
    expect(c.groupingLabel('daily')).not.toBe('');
    expect(c.groupingLabel('nope')).toBe('');
    expect(c.statusLabel('COMPLETED')).not.toBe('');
    expect(c.statusLabel('nope')).toBe('');
    expect(typeof c.tone('COMPLETED')).toBe('string');
    expect(typeof c.tone('nope')).toBe('string');
    c.ngOnDestroy();
  });

  describe('column renderers', () => {
    const render = (c: TrainAdminReportJobs, key: string, row: ReportJob) => c.columns.find((col) => col.key === key)!.render!(row);

    it('formats a full job', () => {
      const c = create();
      const tz = TestBed.inject(RouTimezoneService);
      vi.spyOn(tz, 'formatDateTime').mockImplementation((v: unknown) => `d:${v}`);
      const full = job(1, 'FAILED', { expires_at: '2026-11-01', size_bytes: 1234, failure_reason: 'boom' });
      expect(render(c, 'kind', full)).toBe('adminTrainReportJobs.kinds.tdr');
      expect(render(c, 'format', full)).toBe('CSV');
      expect(render(c, 'from_date', full)).toContain('d:2026-09-01');
      expect(render(c, 'status', full)).toContain('boom');
      expect(render(c, 'requested_at', full)).toBe('d:2026-10-01T10:00:00Z');
      expect(render(c, 'expires_at', full)).toBe('d:2026-11-01');
      expect(render(c, 'size_bytes', full)).toBe('1,234');
      c.ngOnDestroy();
      vi.restoreAllMocks();
    });

    it('falls back for unknown codes and missing values', () => {
      const c = create();
      const tz = TestBed.inject(RouTimezoneService);
      const fmt = vi.spyOn(tz, 'formatDateTime').mockReturnValue('');
      const bare = job(2, 'WEIRD', { kind: 'strange', requested_at: '' });
      expect(render(c, 'kind', bare)).toBe('strange');
      expect(render(c, 'status', bare)).toBe('WEIRD');
      expect(render(c, 'expires_at', bare)).toBe('adminShared.fields.none');
      expect(render(c, 'size_bytes', bare)).toBe('adminShared.fields.none');
      expect(render(c, 'requested_at', bare)).toBe('');
      expect(render(c, 'requested_at', job(3, 'QUEUED'))).toBe('2026-10-01T10:00:00Z');
      fmt.mockImplementation(() => {
        throw new Error('bad');
      });
      expect(render(c, 'requested_at', job(3, 'QUEUED'))).toBe('2026-10-01T10:00:00Z');
      c.ngOnDestroy();
      vi.restoreAllMocks();
    });
  });
});
