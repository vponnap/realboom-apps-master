import { ChangeDetectorRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { partial } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { AuthService } from '../shared/services/auth-service';
import { NotificationService } from '../shared/services/notification-service';
import { Dashboard, DashboardSummary } from './dashboard';

const summary = (over: Partial<DashboardSummary> = {}): DashboardSummary =>
  partial<DashboardSummary>({
    live: { active_drivers: 4, live_rides: 2 },
    today: { revenue: { code: 'INR', value: 12500 }, total_rides: 10, avg_fare: { code: 'INR', value: 120 }, cancellations: 1, new_users: 3, new_driver_signups: 2 },
    pending_approvals: { drivers: 3, vendors: 2, documents_resubmitted: 1 },
    alerts: [{ area: 'A', type: 'surge_zone', multiplier: 1.5 }],
    ride_hour_data: [{ name: '8am', rides: 10 }, { name: '9am', rides: 40 }],
    status_breakdown: [
      { name: 'done', value: 30, color: '#0f0' },
      { name: 'cancelled', value: 10, color: '#f00', percentage: 25 },
      { name: 'zero', value: 0, color: '#00f' },
    ],
    ...over,
  });

describe('Dashboard', () => {
  const api = { get: vi.fn() };
  const auth = { currentUser: null as { name?: string; email?: string } | null };
  const notifications = { error: vi.fn() };
  const cdr = { detectChanges: vi.fn() };
  const tz = { formatLocale: vi.fn() };

  beforeEach(() => {
    vi.useFakeTimers();
    api.get.mockReset().mockReturnValue(of(summary()));
    auth.currentUser = { name: 'Asha', email: 'asha@x.com' };
    notifications.error.mockReset();
    cdr.detectChanges.mockReset();
    tz.formatLocale.mockReset().mockReturnValue('Thursday 22 October');
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [{ provide: RouTimezoneService, useValue: tz }],
    });
  });
  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  function create(): Dashboard {
    return TestBed.runInInjectionContext(
      () => new Dashboard(api as unknown as ApiService, auth as unknown as AuthService, notifications as unknown as NotificationService, cdr as unknown as ChangeDetectorRef, TestBed.inject(TranslateService)),
    );
  }

  it('loads the summary on init and polls every 30 seconds', () => {
    const c = create();
    c.ngOnInit();
    expect(api.get).toHaveBeenCalledWith('/admin/dashboard/summary');
    expect(c.live.active_drivers).toBe(4);
    expect(c.today.revenue).toEqual({ code: 'INR', value: 12500 });
    expect(c.pending.vendors).toBe(2);
    expect(c.alerts).toHaveLength(1);
    expect(c.rideHourData).toHaveLength(2);
    expect(c.statusData.map((s) => s.percentage)).toEqual([75, 25, 0]);
    expect(c.isLoading).toBe(false);
    expect(c.lastUpdated).toBeInstanceOf(Date);
    expect(cdr.detectChanges).toHaveBeenCalled();
    vi.advanceTimersByTime(30_000);
    expect(api.get).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
    vi.advanceTimersByTime(60_000);
    expect(api.get).toHaveBeenCalledTimes(2);
  });

  it('uses defaults and empty chart data when the response is sparse', () => {
    api.get.mockReturnValue(of(partial<DashboardSummary>({})));
    const c = create();
    c.ngOnInit();
    expect(c.live).toEqual({ active_drivers: 0, live_rides: 0 });
    expect(c.today.total_rides).toBe(0);
    expect(c.pending).toEqual({ drivers: 0, vendors: 0, documents_resubmitted: 0 });
    expect(c.alerts).toEqual([]);
    expect(c.rideHourData).toEqual([]);
    expect(c.statusData).toEqual([]);
    expect(c.maxRides).toBe(1);
    c.ngOnDestroy();
  });

  it('fills zero values for missing status segment numbers', () => {
    api.get.mockReturnValue(of(summary({ status_breakdown: [{ name: 'x', value: 0, color: 'red' }] })));
    const c = create();
    c.ngOnInit();
    expect(c.statusData).toEqual([{ name: 'x', value: 0, color: 'red', percentage: 0 }]);
    c.ngOnDestroy();
  });

  it('notifies once on repeated poll failures', () => {
    api.get.mockReturnValue(throwError(() => new Error('down')));
    const c = create();
    c.ngOnInit();
    expect(c.hasError).toBe(true);
    expect(c.isLoading).toBe(false);
    expect(notifications.error).toHaveBeenCalledWith('dashboard.messages.loadFailed');
    c.ngOnDestroy();
  });

  it('does not notify again when already in error state', () => {
    const c = create();
    c.hasError = true;
    api.get.mockReturnValue(throwError(() => new Error('down')));
    c.ngOnInit();
    expect(notifications.error).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('refreshDashboard reloads data and clears the error flag', () => {
    const c = create();
    c.hasError = true;
    c.refreshDashboard();
    expect(c.hasError).toBe(false);
    expect(c.isLoading).toBe(false);
    expect(c.live.live_rides).toBe(2);
    expect(c.statusData[1].percentage).toBe(25);
  });

  it('refreshDashboard handles sparse data', () => {
    api.get.mockReturnValue(of(partial<DashboardSummary>({})));
    const c = create();
    c.refreshDashboard();
    expect(c.alerts).toEqual([]);
    expect(c.statusData).toEqual([]);
    expect(c.rideHourData).toEqual([]);
  });

  it('refreshDashboard reports a failure', () => {
    api.get.mockReturnValue(throwError(() => new Error('down')));
    const c = create();
    c.refreshDashboard();
    expect(c.hasError).toBe(true);
    expect(c.isLoading).toBe(false);
    expect(notifications.error).toHaveBeenCalledWith('dashboard.messages.loadFailed');
  });

  it('computes derived display values', () => {
    const c = create();
    c.today.revenue = { code: 'INR', value: 12500 };
    expect(c.revenueDisplay).toBe('₹12.5K');
    c.today.revenue = null;
    expect(c.revenueDisplay).toBe('₹0.0K');
    c.pending = { drivers: 3, vendors: 2, documents_resubmitted: 9 };
    expect(c.totalPendingApprovals).toBe(5);
    expect(c.getPendingCount('documents_resubmitted')).toBe(9);
    expect(c.getPendingCount('unknown')).toBe(0);
    c.rideHourData = [{ name: 'a', rides: 50 }, { name: 'b', rides: 200 }];
    expect(c.maxRides).toBe(200);
    expect(c.getBarHeightPct(50)).toBe(25);
    expect(c.userName).toBe('Asha');
  });

  it('builds the user name from the email or a default', () => {
    const c = create();
    auth.currentUser = { email: 'bob@x.com' };
    expect(c.userName).toBe('bob');
    auth.currentUser = null;
    expect(c.userName).toBe('dashboard.defaultUserName');
  });

  it.each([
    [9, 'morning'],
    [13, 'afternoon'],
    [20, 'evening'],
  ])('greets by hour of day (%i)', (hour, key) => {
    vi.setSystemTime(new Date(2026, 9, 22, hour, 0, 0));
    expect(create().greeting).toBe(`dashboard.greeting.${key}`);
  });

  it('formats today through the timezone service', () => {
    expect(create().todayLabel).toBe('Thursday 22 October');
    expect(tz.formatLocale).toHaveBeenCalledWith(expect.any(Date), 'date', { weekday: 'long', day: 'numeric', month: 'long' }, 'en-IN');
  });

  it('describes alerts by type', () => {
    const c = create();
    expect(c.getAlertText({ area: 'A', type: 'surge_zone', multiplier: 2 })).toBe('dashboard.alerts.surge');
    expect(c.getAlertText({ area: 'A', type: 'driver_deficit', deficit_pct: 30 })).toBe('dashboard.alerts.deficit');
  });

  it('builds donut segments proportional to the status counts', () => {
    const c = create();
    c.statusData = [
      { name: 'a', value: 75, color: 'g', percentage: 0 },
      { name: 'b', value: 25, color: 'r', percentage: 0 },
    ];
    const [a, b] = c.getDonutSegments();
    const circ = 2 * Math.PI * 54;
    expect(a.percentage).toBe(75);
    expect(a.dasharray).toBe(`${(circ * 0.75).toFixed(2)} ${(circ * 0.25).toFixed(2)}`);
    expect(a.dashoffset).toBe((-0).toFixed(2));
    expect(b.dashoffset).toBe((-(0.75 * 360) * circ / 360).toFixed(2));
    c.statusData = [{ name: 'z', value: 0, color: 'g', percentage: 0 }];
    expect(c.getDonutSegments()[0].percentage).toBe(0);
  });
});
