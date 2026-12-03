import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';

import { REPORTS_PRIVILEGES } from '../core/constants/reports-privileges.constants';
import { LoaderService } from '../shared/service/loader.service';
import { PostService } from '../shared/service/post.service';
import { ToastService } from '../shared/service/toast.service';
import { HomeComponent } from './home.component';

describe('HomeComponent', () => {
  const doPost = vi.fn();
  const doPostGetAllWithSearch = vi.fn();
  const can = vi.fn();

  function create(): HomeComponent {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [{ provide: RouPrivilegeAccessService, useValue: { can } }],
    });
    return TestBed.runInInjectionContext(
      () => new HomeComponent({ doPost, doPostGetAllWithSearch } as unknown as PostService, new LoaderService(), { success: vi.fn(), error: vi.fn() } as unknown as ToastService),
    );
  }

  beforeEach(() => {
    vi.resetAllMocks();
    doPost.mockReturnValue(of({ success: true, message: 'ok', responseObject: { totalReportsGenerated: 10, totalReportsFailed: 2, csvGeneratedCount: 4, csvFailedCount: 1 } }));
    doPostGetAllWithSearch.mockReturnValue(of({ success: true, message: 'ok', responseObject: { records: [{ fileName: 'r' }] } }));
  });

  it('loads the counters and the active products for the default period, and the activity list with the generated-reports privilege', () => {
    can.mockReturnValue(true);
    const c = create();
    c.ngOnInit();
    expect(can).toHaveBeenCalledWith(REPORTS_PRIVILEGES.generatedQuery);
    expect(doPost).toHaveBeenCalledWith('/stats/count', { frequencyEnum: 'LAST_7_DAYS' });
    expect(doPost).toHaveBeenCalledWith('/stats/active-products', { frequencyEnum: 'LAST_7_DAYS' });
    expect(doPostGetAllWithSearch).toHaveBeenCalledTimes(1);
    expect(c.totalReportsGeneratedToday).toBe(10);
    expect(c.activities).toHaveLength(1);
  });

  it('does not read the reports search (and hides the activity list) without the generated-reports privilege', () => {
    can.mockReturnValue(false);
    const c = create();
    c.ngOnInit();
    expect(c.canSeeActivity).toBe(false);
    expect(doPostGetAllWithSearch).not.toHaveBeenCalled();
    expect(doPost).toHaveBeenCalledTimes(2);
  });

  it('treats SENT and UPLOADED as delivered and every other status as failed', () => {
    can.mockReturnValue(true);
    const c = create();
    expect(c.getStatus('sent')).toBe('reports.dashboard.activity.successfully');
    expect(c.getStatus('UPLOADED')).toBe('reports.dashboard.activity.successfully');
    expect(c.getStatus('FAILED')).toBe('reports.dashboard.activity.failed');
    expect(c.getStatus(undefined as unknown as string)).toBe('reports.dashboard.activity.failed');
  });

  it('computes the date range of each period and rejects an unknown one', () => {
    can.mockReturnValue(true);
    const c = create();
    const today = new Date().toISOString().split('T')[0];
    expect(c.getDateRange('LAST_24_HOURS')).toEqual({ startDate: today, endDate: today });
    expect(c.getDateRange('CURRENT_YEAR').startDate < today).toBe(true);
    expect(() => c.getDateRange('NOPE')).toThrow();
  });

  it('shows relative times with the singular or plural key', () => {
    can.mockReturnValue(true);
    const c = create();
    const ago = (ms: number): string => {
      const d = new Date(Date.now() - ms);
      const pad = (n: number): string => String(n).padStart(2, '0');
      return c.timeAgo(`${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`, `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`);
    };
    expect(ago(5_000)).toBe('reports.dashboard.timeAgo.justNow');
    expect(ago(3 * 60_000)).toBe('reports.dashboard.timeAgo.minutesAgo');
    expect(ago(3 * 3_600_000)).toBe('reports.dashboard.timeAgo.hoursAgo');
    expect(c.timeAgo('garbage', 'x')).toBe('reports.dashboard.timeAgo.invalidDate');
  });
});
