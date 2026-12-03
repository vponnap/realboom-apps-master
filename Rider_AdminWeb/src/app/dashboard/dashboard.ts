import { Component, OnInit, OnDestroy, ChangeDetectorRef, inject } from '@angular/core';
import { RouAmount, RouBriefingNote, RouChartSpec, RouDecisionItem, RouTimezoneService, ROU_AMOUNT_FALLBACK_CURRENCY, rouAmountCode, rouAmountValue, rouCurrencySymbol } from 'rou-shared-lib';
import { DashboardKpiCard, dashboardBriefing, dashboardKpiCards, pendingDecisions, rideHourSpec, statusSpec } from './dashboard.helpers';
import { ApiService } from '../shared/services/api-service';
import { AuthService } from '../shared/services/auth-service';
import { NotificationService } from '../shared/services/notification-service';
import { interval, Subscription } from 'rxjs';
import { switchMap, startWith } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';

export interface DashboardAlert {
  area: string;
  type: 'surge_zone' | 'driver_deficit';
  multiplier?: number;
  deficit_pct?: number;
}

export interface DashboardLive {
  active_drivers: number;
  live_rides: number;
}

export interface DashboardToday {
  /** Money arrives as { code, value } (a legacy bare number is still read during the rollout). */
  revenue: RouAmount | null;
  total_rides: number;
  avg_fare: RouAmount | null;
  cancellations: number;
  new_users: number;
  new_driver_signups: number;
}

export interface DashboardPending {
  drivers: number;
  vendors: number;
  documents_resubmitted: number;
}

export interface DashboardSummary {
  live: DashboardLive;
  today: DashboardToday;
  pending_approvals: DashboardPending;
  alerts: DashboardAlert[];
  ride_hour_data?: RideHourData[];
  status_breakdown?: Array<Omit<StatusSegment, 'percentage'> & { percentage?: number }>;
}

export interface RideHourData {
  name: string;
  rides: number;
}

export interface StatusSegment {
  name: string;
  value: number;
  color: string;
  percentage: number;
}

@Component({
  selector: 'app-dashboard',
  standalone: false,
  templateUrl: './dashboard.html',
  styleUrls: ['./dashboard.scss'],
})
export class Dashboard implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  isLoading = true;
  hasError = false;
  lastUpdated: Date | null = null;

  live: DashboardLive = { active_drivers: 0, live_rides: 0 };
  today: DashboardToday = { revenue: null, total_rides: 0, avg_fare: null, cancellations: 0, new_users: 0, new_driver_signups: 0 };
  pending: DashboardPending = { drivers: 0, vendors: 0, documents_resubmitted: 0 };
  alerts: DashboardAlert[] = [];

  rideHourData: RideHourData[] = [
    { name: '8am', rides: 320 },
    { name: '10am', rides: 480 },
    { name: '12pm', rides: 390 },
    { name: '2pm', rides: 280 },
    { name: '4pm', rides: 420 },
    { name: '6pm', rides: 620 },
    { name: '8pm', rides: 540 },
    { name: '10pm', rides: 290 },
  ];

  statusData: StatusSegment[] = [
    { name: 'dashboard.statusNames.completed', value: 35102, color: '#10b981', percentage: 0 },
    { name: 'dashboard.statusNames.cancelledByUser', value: 2100, color: '#f59e0b', percentage: 0 },
    { name: 'dashboard.statusNames.cancelledByDriver', value: 1221, color: '#ef4444', percentage: 0 },
  ];

  pendingActions = [
    { label: 'dashboard.pendingActions.driverKyc', key: 'drivers', colorClass: 'text-orange', link: '/drivers' },
    { label: 'dashboard.pendingActions.vendorApprovals', key: 'vendors', colorClass: 'text-purple', link: '/vendors' },
    { label: 'dashboard.pendingActions.documentResubmissions', key: 'documents_resubmitted', colorClass: 'text-blue', link: '/drivers' },
  ];

  /** What the home draws; rebuilt once per read of the summary (not per change detection) so the charts only redraw on new data. */
  kpiCards: DashboardKpiCard[] = [];
  rideHourChart: RouChartSpec | null = null;
  statusChart: RouChartSpec | null = null;
  decisions: RouDecisionItem[] = [];
  briefing: { headline: string; emphasis: string; notes: RouBriefingNote[] } = { headline: '', emphasis: '', notes: [] };

  get revenueDisplay(): string {
    const revenue = this.today.revenue;
    return rouCurrencySymbol(rouAmountCode(revenue, ROU_AMOUNT_FALLBACK_CURRENCY), 'en-IN') + ((rouAmountValue(revenue) ?? 0) / 1000).toFixed(1) + 'K';
  }

  get totalPendingApprovals(): number {
    return (this.pending.drivers || 0) + (this.pending.vendors || 0);
  }

  get maxRides(): number {
    return Math.max(...this.rideHourData.map(d => d.rides), 1);
  }

  get statusTotal(): number {
    return this.statusData.reduce((sum, s) => sum + s.value, 0);
  }

  private pollSub: Subscription | null = null;

  get greeting(): string {
    const h = new Date().getHours();
    if (h < 12) return this.translate.instant('dashboard.greeting.morning');
    if (h < 17) return this.translate.instant('dashboard.greeting.afternoon');
    return this.translate.instant('dashboard.greeting.evening');
  }

  get userName(): string {
    const user = this.auth.currentUser;
    return user?.name || user?.email?.split('@')[0] || this.translate.instant('dashboard.defaultUserName');
  }

  get todayLabel(): string {
    return this.rouTimezone.formatLocale(new Date(), 'date', { weekday: 'long', day: 'numeric', month: 'long' }, 'en-IN');
  }

  constructor(
    private api: ApiService,
    private auth: AuthService,
    private notifications: NotificationService,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.computeStatusPercentages();
    this.pollSub = interval(30000)
      .pipe(
        startWith(0),
        switchMap(() => this.api.get<DashboardSummary>('/admin/dashboard/summary')),
      )
      .subscribe({
        next: (data) => {
          this.hasError = false;
          this.live = data.live || { active_drivers: 0, live_rides: 0 };
          this.today = data.today || { revenue: null, total_rides: 0, avg_fare: null, cancellations: 0, new_users: 0, new_driver_signups: 0 };
          this.pending = data.pending_approvals || { drivers: 0, vendors: 0, documents_resubmitted: 0 };
          this.alerts = data.alerts || [];
          this.rideHourData = data.ride_hour_data?.length ? data.ride_hour_data : [];
          this.statusData = data.status_breakdown?.length
            ? data.status_breakdown.map(segment => ({
                name: segment.name,
                value: segment.value || 0,
                color: segment.color,
                percentage: segment.percentage || 0,
              }))
            : [];
          this.computeStatusPercentages();
          this.rebuildView();
          this.lastUpdated = new Date();
          this.isLoading = false;
          this.cdr.detectChanges();
        },
        error: () => {
          if (!this.hasError) {
            this.notifications.error(this.translate.instant('dashboard.messages.loadFailed'));
          }
          this.hasError = true;
          this.isLoading = false;
          this.cdr.detectChanges();
        },
      });
  }

  ngOnDestroy(): void {
    this.pollSub?.unsubscribe();
  }

  refreshDashboard(): void {
    this.isLoading = true;
    this.hasError = false;
    this.api.get<DashboardSummary>('/admin/dashboard/summary').subscribe({
      next: (data) => {
        this.live = data.live || { active_drivers: 0, live_rides: 0 };
        this.today = data.today || { revenue: null, total_rides: 0, avg_fare: null, cancellations: 0, new_users: 0, new_driver_signups: 0 };
        this.pending = data.pending_approvals || { drivers: 0, vendors: 0, documents_resubmitted: 0 };
        this.alerts = data.alerts || [];
        this.rideHourData = data.ride_hour_data?.length ? data.ride_hour_data : [];
        this.statusData = data.status_breakdown?.length
          ? data.status_breakdown.map(segment => ({
              name: segment.name,
              value: segment.value || 0,
              color: segment.color,
              percentage: segment.percentage || 0,
            }))
          : [];
        this.computeStatusPercentages();
        this.rebuildView();
        this.lastUpdated = new Date();
        this.isLoading = false;
        this.cdr.detectChanges();
      },
      error: () => {
        this.hasError = true;
        this.isLoading = false;
        this.notifications.error(this.translate.instant('dashboard.messages.loadFailed'));
        this.cdr.detectChanges();
      },
    });
  }

  getPendingCount(key: string): number {
    return (this.pending as any)[key] || 0;
  }

  getAlertText(alert: DashboardAlert): string {
    if (alert.type === 'surge_zone') {
      return this.translate.instant('dashboard.alerts.surge', { multiplier: alert.multiplier });
    }
    return this.translate.instant('dashboard.alerts.deficit', { pct: alert.deficit_pct });
  }

  getBarHeightPct(rides: number): number {
    return Math.round((rides / this.maxRides) * 100);
  }

  private rebuildView(): void {
    const t = (key: string, params?: Record<string, unknown>): string => this.translate.instant(key, params);
    this.kpiCards = dashboardKpiCards(this.live, this.today, this.pending, t);
    this.rideHourChart = rideHourSpec(this.rideHourData, t('dashboard.charts.rideVolume.title'));
    this.statusChart = statusSpec(this.statusData, t);
    this.decisions = pendingDecisions(this.pending, this.pendingActions, t);
    this.briefing = dashboardBriefing(this.pending, this.live, t);
  }

  private computeStatusPercentages(): void {
    const total = this.statusTotal;
    this.statusData = this.statusData.map(s => ({
      ...s,
      percentage: total > 0 ? Math.round((s.value / total) * 100) : 0,
    }));
  }

  getDonutSegments(): Array<{ name: string; color: string; value: number; percentage: number; dasharray: string; dashoffset: string }> {
    const circumference = 2 * Math.PI * 54;
    let offset = 0;
    const total = this.statusTotal;
    return this.statusData.map(s => {
      const pct = total > 0 ? s.value / total : 0;
      const dash = circumference * pct;
      const segment = {
        name: s.name,
        color: s.color,
        value: s.value,
        percentage: Math.round(pct * 100),
        dasharray: `${dash.toFixed(2)} ${(circumference - dash).toFixed(2)}`,
        dashoffset: (-offset * circumference / 360).toFixed(2),
      };
      offset += pct * 360;
      return segment;
    });
  }
}
