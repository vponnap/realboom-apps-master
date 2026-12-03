import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CommonModule } from '@angular/common';
import { TranslateModule } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';
import { createInContext, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { TrainAdminDashboard } from './dashboard';
import { DashboardChart, DashboardRecentBooking, DashboardSummary } from './dashboard.models';
import { TrainDashboardService } from './dashboard.service';
import { TrendChart } from './trend-chart/trend-chart';

const week: DashboardChart = { bookingTrend: [{ day: 'Mon', bookings: 2, revenue: { code: 'INR', value: 100 } }, { day: 'Tue', bookings: 4, revenue: { code: 'INR', value: 300 } }] };
const month: DashboardChart = { bookingTrend: [{ day: '1', bookings: 9, revenue: { code: 'INR', value: 1 } }] };

function recent(over: Partial<DashboardRecentBooking> = {}): DashboardRecentBooking {
  return partial<DashboardRecentBooking>({ id: 'b', pnr: '123', userName: 'Asha', userPhone: '90', trainNumber: '12', trainName: 'Exp', from: 'A', to: 'B', amount: { code: 'INR', value: 50 }, paymentStatus: 'captured', bookingStatus: 'Confirmed', ...over });
}

function summary(): DashboardSummary {
  return partial<DashboardSummary>({
    metrics: { bookingsToday: 5, bookingsTodayDelta: 10, revenueToday: { code: 'INR', value: 100 }, revenueTodayDelta: -5, activeUsers: 3, activeUsersDelta: 0, successRate: 90, successRateDelta: 1, pendingBookings: 1, failedBookings: 2, refundsToday: 0, pendingTdrs: 0 },
    statusDistribution: [{ name: 'Confirmed', value: 8 }, { name: 'Failed', value: 2 }],
    recentActivity: [recent()],
  });
}

describe('TrainAdminDashboard', () => {
  const service = { summary: vi.fn(), chart: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed') };

  beforeEach(() => {
    service.summary.mockReset().mockReturnValue(of(summary()));
    service.chart.mockReset().mockImplementation((p: string) => of(p === '7d' ? week : month));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainDashboardService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
      ],
    });
  });

  function create(): TrainAdminDashboard {
    const c = createInContext(TrainAdminDashboard);
    c.ngOnInit();
    return c;
  }

  it('loads summary, revenue bars, trend and the status legend', () => {
    const c = create();
    expect(c.summary?.metrics.bookingsToday).toBe(5);
    expect(c.revenueWeek.map((p) => p.value)).toEqual([100, 300]);
    expect(c.trend.map((p) => p.value)).toEqual([2, 4]);
    expect(c.legend.map((l) => l.percent)).toEqual([80, 20]);
    expect(c.donutBackground).toContain('gradient');
    expect(c.recent).toHaveLength(1);
    expect(c.metricValue(c.metricDefinitions[0])).toBe(5);
    const revenue = c.metricDefinitions.find((d) => d.key === 'revenueToday')!;
    expect(c.metricValue(revenue)).toBe(100);
    expect(c.metricAmount(revenue)).toEqual({ code: 'INR', value: 100 });
    expect(c.metricDelta(c.metricDefinitions[0])?.direction).toBe('up');
    expect(c.metricDelta(c.metricDefinitions[1])?.direction).toBe('down');
    const noDelta = c.metricDefinitions.find((d) => !d.deltaKey);
    expect(noDelta && c.metricDelta(noDelta)).toBeNull();
    c.ngOnDestroy();
  });

  it('fetches the trend of another period and restores the week from cache', () => {
    const c = create();
    service.chart.mockClear();
    c.setPeriod('30d');
    expect(c.trend.map((p) => p.value)).toEqual([9]);
    c.setPeriod('30d');
    expect(service.chart).toHaveBeenCalledTimes(1);
    c.setPeriod('7d');
    expect(service.chart).toHaveBeenCalledTimes(1);
    expect(c.trend.map((p) => p.value)).toEqual([2, 4]);
  });

  it('reports a trend error and cancels an in-flight trend request', () => {
    const c = create();
    const pending = new Subject<DashboardChart>();
    service.chart.mockReturnValue(pending);
    c.setPeriod('90d');
    expect(c.trendLoading).toBe(true);
    service.chart.mockReturnValue(throwError(() => new Error('x')));
    c.setPeriod('30d');
    expect(c.trendError).toBe('failed');
    expect(c.trendLoading).toBe(false);
  });

  it('shows an error when the summary cannot load and handles missing data', () => {
    service.summary.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    expect(c.recent).toEqual([]);
    expect(c.metricValue(c.metricDefinitions[0])).toBe(0);
    expect(c.metricDelta(c.metricDefinitions[0])).toBeNull();
  });

  it('loads the long period alongside the week when it is the active one', () => {
    const c = create();
    c.period = '30d';
    c.load();
    expect(c.trend.map((p) => p.value)).toEqual([9]);
  });

  it('labels statuses and renders recent columns', () => {
    const c = create();
    expect(c.statusLabel(null)).toBe('');
    expect(c.statusLabel('Strange')).toBe('Strange');
    expect(c.statusLabel('Confirmed')).toBeTruthy();
    expect(c.userLabel(recent({ userName: null }))).toBe('90');
    const blank = recent({ pnr: null, userName: null, userPhone: null, amount: null, from: null, to: null, trainName: null, paymentStatus: null });
    for (const col of c.recentColumns) {
      expect(typeof col.render?.(recent())).toBe('string');
      expect(typeof col.render?.(blank)).toBe('string');
    }
    expect(c.recentColumns.find((x) => x.key === 'amount')?.render?.(blank)).toBe('adminShared.fields.none');
  });
});

describe('TrendChart', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({ declarations: [TrendChart], imports: [CommonModule], schemas: [NO_ERRORS_SCHEMA] }).compileComponents();
  });

  it('draws a line with dots and a label per point', () => {
    const fixture = TestBed.createComponent(TrendChart);
    fixture.componentInstance.points = [{ label: 'Mon', value: 1 }, { label: 'Tue', value: 3 }];
    fixture.componentInstance.ngOnChanges();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('circle').length).toBe(2);
    expect(el.querySelector('polyline')).not.toBeNull();
    expect(el.querySelectorAll('figcaption span').length).toBe(2);
  });

  it('draws bars in the bar variant', () => {
    const fixture = TestBed.createComponent(TrendChart);
    fixture.componentInstance.variant = 'bars';
    fixture.componentInstance.points = [{ label: 'Mon', value: 1 }, { label: 'Tue', value: 3 }, { label: 'Wed', value: 0 }];
    fixture.componentInstance.ngOnChanges();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('rect').length).toBe(3);
    expect(el.querySelector('polyline')).toBeNull();
  });
});
