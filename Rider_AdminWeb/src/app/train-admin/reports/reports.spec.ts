import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { createInContext, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { TrainAdminReports } from './reports';
import { ClassDistribution, PerformanceReport, TdrReport } from './reports.models';
import { TrainReportsService } from './reports.service';

describe('TrainAdminReports', () => {
  const service = { classDistribution: vi.fn(), performance: vi.fn(), tdr: vi.fn(), downloadCsv: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn() };
  const notifier = { success: vi.fn() };
  const classes = partial<ClassDistribution>({ rows: [{ class_code: 'SL', name: 'Sleeper', bookings: 4, revenue: { code: 'INR', value: 400 } }, { class_code: '3A', name: '3AC', bookings: 10, revenue: { code: 'INR', value: 100 } }] });
  const tdr = partial<TdrReport>({ timeSeries: [{ period: 'd', cancelled: 3, refunded: 7 }] });

  beforeEach(() => {
    service.classDistribution.mockReset().mockReturnValue(of(classes));
    service.performance.mockReset().mockReturnValue(of(partial<PerformanceReport>({})));
    service.tdr.mockReset().mockReturnValue(of(tdr));
    service.downloadCsv.mockReset().mockReturnValue(of('file.csv'));
    errors.notify.mockClear();
    notifier.success.mockClear();
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainReportsService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
      ],
    });
  });

  function create(): TrainAdminReports {
    const c = createInContext(TrainAdminReports);
    c.ngOnInit();
    return c;
  }

  it('generates the three blocks for the default range on init', () => {
    const c = create();
    expect(service.classDistribution).toHaveBeenCalledWith({ from: c.range.from, to: c.range.to, grouping: 'daily' });
    expect(c.classDistribution.data).toBe(classes);
    expect(c.performance.loading).toBe(false);
    expect(c.tdr.data).toBe(tdr);
    expect(c.classMaxBookings).toBe(10);
    expect(c.classMaxRevenue).toBe(400);
    expect(c.tdrMax).toBe(7);
    expect(c.pct(5, 10)).toBe(50);
    expect(c.pct({ code: 'INR', value: 5 }, 10)).toBe(50);
    expect(c.trackByIndex(3)).toBe(3);
    expect(c.groupingLabel('daily')).toBeTruthy();
    c.ngOnDestroy();
  });

  it('does not call the server for a reversed range', () => {
    const c = create();
    service.classDistribution.mockClear();
    c.form.patchValue({ from: '2026-10-10', to: '2026-10-01' });
    c.generate();
    expect(c.rangeInvalid).toBe(true);
    expect(service.classDistribution).not.toHaveBeenCalled();
    c.form.patchValue({ from: '' });
    c.generate();
    expect(service.classDistribution).not.toHaveBeenCalled();
  });

  it('keeps each block failure separate', () => {
    service.performance.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.performance.error).toBe('failed');
    expect(c.performance.data).toBeNull();
    expect(c.tdr.data).toBe(tdr);
  });

  it('downloads a csv once, and reports success or failure', () => {
    const c = create();
    c.download('tdr');
    expect(service.downloadCsv).toHaveBeenCalledWith('tdr', { from: c.range.from, to: c.range.to, grouping: 'daily' });
    expect(notifier.success).toHaveBeenCalled();
    expect(c.downloading).toBeNull();
    service.downloadCsv.mockReturnValue(throwError(() => new Error('x')));
    c.download('performance');
    expect(errors.notify).toHaveBeenCalled();
    c.downloading = 'tdr';
    c.download('tdr');
    expect(service.downloadCsv).toHaveBeenCalledTimes(2);
  });

  it('ignores a download before any report was generated', () => {
    const c = createInContext(TrainAdminReports);
    c.download('tdr');
    expect(service.downloadCsv).not.toHaveBeenCalled();
    expect(c.classMaxBookings).toBe(0);
  });
});
