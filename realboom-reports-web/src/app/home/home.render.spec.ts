import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { By } from '@angular/platform-browser';
import { ROU_PRIVILEGES_STORAGE_KEY, RouSearchableSelect } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { refresh } from '../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../core/constants/reports-privileges.constants';
import { DashboardGraphComponent } from '../shared/dashboard-graph/dashboard-graph.component';
import { ReportsGenericModule } from '../reports-generic/reports-generic.module';
import { PostService } from '../shared/service/post.service';
import { ToastService } from '../shared/service/toast.service';
import { HomeComponent } from './home.component';

type Spy = ReturnType<typeof vi.fn>;

function stamp(msAgo: number): { date: string; time: string } {
  const d = new Date(Date.now() - msAgo);
  const pad = (n: number): string => String(n).padStart(2, '0');
  return { date: `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`, time: `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}` };
}

describe('HomeComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<HomeComponent>;
  let post: Record<'doPost' | 'doPostGetAllWithSearch', Spy>;
  let toaster: { success: Spy; error: Spy };
  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';

  async function open(privileges: string[] = Object.values(REPORTS_PRIVILEGES)): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    const recent = stamp(5 * 60_000);
    post = {
      doPost: vi.fn((path: string) =>
        of(
          path.includes('analytics')
            ? { success: true, message: 'ok', responseObject: { data: [1, 2], labels: ['a', 'b'], xaxis: { categories: ['x', 'y'] } } }
            : path.includes('active')
            ? { success: true, message: 'ok', responseObject: [{ productName: 'Switch', total: 12, successRate: 99, statusColor: 'green' }] }
            : { success: true, message: 'ok', responseObject: { totalReportsGenerated: 10, totalReportsFailed: 2, xlsxGeneratedCount: 3, xlsxFailedCount: 1, csvGeneratedCount: 4, csvFailedCount: 0, pdfGeneratedCount: 3, pdfFailedCount: 1 } },
        ),
      ),
      doPostGetAllWithSearch: vi.fn(() =>
        of({
          success: true,
          message: 'ok',
          responseObject: {
            records: [
              { fileName: 'daily.pdf', deliveryStatus: 'SENT', deliveryChannel: 'SMTP', productName: 'Switch', fileGeneratedDate: recent.date, fileGeneratedTime: recent.time },
              { fileName: 'bad.csv', deliveryStatus: 'FAILED', productName: 'Wallet', fileGeneratedDate: '2020-01-01', fileGeneratedTime: '10:00:00' },
              ...Array.from({ length: 5 }, (_, i) => ({ fileName: `f${i}`, deliveryStatus: 'SENT', productName: 'Switch', fileGeneratedDate: recent.date, fileGeneratedTime: recent.time })),
            ],
          },
        }),
      ),
    };
    toaster = { success: vi.fn(), error: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [provideNoopAnimations(), { provide: PostService, useValue: post }, { provide: ToastService, useValue: toaster }],
    });
    // the charts (apexcharts needs real SVG geometry) have their own spec: only their host element is rendered here
    TestBed.overrideComponent(DashboardGraphComponent, { set: { template: '<div class="graph-stub"></div>', styles: [], styleUrl: undefined, templateUrl: undefined } });
    fixture = TestBed.createComponent(HomeComponent);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('shows the counters, the active products and the recent activity', async () => {
    await open();
    expect(text()).toContain('10');
    expect(text()).toContain('Switch');
    expect(root().querySelectorAll('.report-item').length).toBe(1);
    expect(root().querySelectorAll('.activity-row').length).toBe(7);
    expect(root().querySelectorAll('app-dashboard-graph').length).toBe(2);
    expect(text()).toContain('Wallet');
    const list = root().querySelector<HTMLElement>('.activity-list')!;
    expect(list.style.maxHeight).toBe('475px');
  });

  it('hides the activity list and reads no search without the generated-reports privilege', async () => {
    await open([REPORTS_PRIVILEGES.configQuery]);
    expect(root().querySelector('.recent-activity-container')).toBeNull();
    expect(post.doPostGetAllWithSearch).not.toHaveBeenCalled();
  });

  it('reloads the data when a period is picked', async () => {
    await open();
    const component = fixture.componentInstance;
    post.doPost.mockClear();
    post.doPostGetAllWithSearch.mockClear();
    const selects = Array.from(root().querySelectorAll('rou-searchable-select'));
    expect(selects.length).toBe(3);
    selects.forEach((_, i) => {
      const dropdown = fixture.debugElement.queryAll(By.directive(RouSearchableSelect))[i].componentInstance as RouSearchableSelect;
      dropdown.onFreeText('reports.dashboard.filters.last30Days');
    });
    expect(post.doPost).toHaveBeenCalledTimes(2);
    expect(post.doPost).toHaveBeenCalledWith(expect.anything(), { frequencyEnum: 'LAST_30_DAYS' });
    expect(post.doPostGetAllWithSearch).toHaveBeenCalledTimes(1);
    expect(component.filterSelectedforCount).toBe('LAST_30_DAYS');
    expect(component.filterSelected).toBe('LAST_30_DAYS');
    expect(component.filterSelectedforActivity).toBe('LAST_30_DAYS');
    expect(component.filters.length).toBeGreaterThan(1);
  });

  it('reports failed dashboard calls', async () => {
    await open();
    const c = fixture.componentInstance;
    post.doPost.mockReturnValue(of({ success: false, message: 'refused' }));
    c.getLiveMetrics('LAST_7_DAYS');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
    c.getActiveProducts('LAST_7_DAYS');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
    post.doPost.mockReturnValue(throwError(() => ({ errorMessage: 'down' })));
    c.getLiveMetrics('LAST_7_DAYS');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'down');
    c.getActiveProducts('LAST_7_DAYS');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'down');
    post.doPostGetAllWithSearch.mockReturnValue(of({ success: false, message: 'none', responseObject: {} }));
    c.getRecentActivities('LAST_7_DAYS');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'none');
    post.doPostGetAllWithSearch.mockReturnValue(throwError(() => ({ errorMessage: 'search down' })));
    c.getRecentActivities('LAST_7_DAYS');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'search down');
  });

  it('computes every relative time bucket and every period range, and stops its timer on destroy', async () => {
    await open();
    const c = fixture.componentInstance;
    const ago = (ms: number): string => {
      const s = stamp(ms);
      return c.timeAgo(s.date, s.time);
    };
    const day = 86_400_000;
    expect(ago(1_000)).toBe('reports.dashboard.timeAgo.justNow');
    expect(ago(90_000)).toBe('reports.dashboard.timeAgo.minuteAgo');
    expect(ago(3_700_000)).toBe('reports.dashboard.timeAgo.hourAgo');
    expect(ago(day + 3_600_000)).toBe('reports.dashboard.timeAgo.dayAgo');
    expect(ago(5 * day)).toBe('reports.dashboard.timeAgo.daysAgo');
    expect(ago(40 * day)).toBe('reports.dashboard.timeAgo.monthAgo');
    expect(ago(100 * day)).toBe('reports.dashboard.timeAgo.monthsAgo');
    expect(ago(400 * day)).toBe('reports.dashboard.timeAgo.yearAgo');
    expect(ago(800 * day)).toBe('reports.dashboard.timeAgo.yearsAgo');
    ['LAST_7_DAYS', 'CURRENT_MONTH', 'LAST_30_DAYS'].forEach((f) => expect(c.getDateRange(f).startDate <= c.getDateRange(f).endDate).toBe(true));
    c.intervalId = setInterval(() => undefined, 1000);
    const clear = vi.spyOn(globalThis, 'clearInterval');
    c.ngOnDestroy();
    expect(clear).toHaveBeenCalledWith(c.intervalId);
  });
});
