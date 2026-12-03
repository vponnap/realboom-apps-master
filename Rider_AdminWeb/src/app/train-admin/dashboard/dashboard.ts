import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouCommonTableColumn, rouAmountValue } from 'rou-shared-lib';
import { Subject, forkJoin, of } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import {
  DASHBOARD_PERIODS,
  DEFAULT_DASHBOARD_PERIOD,
  METRIC_DEFINITIONS,
  METRIC_TONE_ICON_CLASS,
  MetricDefinition,
  RECENT_TABLE_COLUMNS,
  REVENUE_BARS_PERIOD,
  STATUS_LABEL_KEYS,
} from './dashboard.constants';
import {
  ChartPoint,
  DashboardChart,
  DashboardPeriod,
  DashboardRecentBooking,
  DashboardStatusSlice,
  DashboardSummary,
} from './dashboard.models';
import { formatTrainMoney } from '../bookings/bookings.service';
import { TrainDashboardService } from './dashboard.service';
import { FormattedDelta, donutGradient, formatDelta, sharePercent, statusColor } from './dashboard.utils';

export interface StatusLegendItem {
  name: string;
  value: number;
  percent: number;
  color: string;
}

@Component({
  selector: 'app-train-admin-dashboard',
  standalone: false,
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class TrainAdminDashboard implements OnInit, OnDestroy {
  private readonly service = inject(TrainDashboardService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private trendRequest$ = new Subject<void>();

  readonly periods = DASHBOARD_PERIODS;
  readonly metricDefinitions = METRIC_DEFINITIONS;
  readonly toneIconClass = METRIC_TONE_ICON_CLASS;
  recentColumns: RouCommonTableColumn<DashboardRecentBooking>[] = [];

  period: DashboardPeriod = DEFAULT_DASHBOARD_PERIOD;
  loading = true;
  errorMessage = '';
  summary: DashboardSummary | null = null;
  lastUpdated: Date | null = null;

  trendLoading = false;
  trendError = '';
  trend: ChartPoint[] = [];
  revenueWeek: ChartPoint[] = [];
  legend: StatusLegendItem[] = [];
  donutBackground = '';

  private weekChart: DashboardChart | null = null;

  ngOnInit(): void {
    this.recentColumns = this.buildRecentColumns();
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.trendRequest$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.trendLoading = false;
    this.trendRequest$.next();
    forkJoin({
      summary: this.service.summary(),
      week: this.service.chart(REVENUE_BARS_PERIOD),
      trend: this.period === REVENUE_BARS_PERIOD ? of(null) : this.service.chart(this.period),
    })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: ({ summary, week, trend }) => {
          this.loading = false;
          this.lastUpdated = new Date();
          this.summary = summary;
          this.weekChart = week;
          this.revenueWeek = this.revenuePoints(week);
          this.trendError = '';
          this.trend = this.bookingPoints(trend ?? week);
          this.buildStatus(summary.statusDistribution ?? []);
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminTrainDashboard.loadError');
        },
      });
  }

  setPeriod(period: DashboardPeriod): void {
    if (period === this.period) return;
    this.period = period;
    this.trendError = '';
    this.trendRequest$.next();
    if (period === REVENUE_BARS_PERIOD && this.weekChart) {
      this.trend = this.bookingPoints(this.weekChart);
      return;
    }
    this.trendLoading = true;
    this.service
      .chart(period)
      .pipe(takeUntil(this.trendRequest$), takeUntil(this.destroy$))
      .subscribe({
        next: (chart) => {
          this.trendLoading = false;
          this.trend = this.bookingPoints(chart);
        },
        error: (e: unknown) => {
          this.trendLoading = false;
          this.trendError = this.errors.messageFor(e, 'adminTrainDashboard.chartError');
        },
      });
  }

  metricValue(def: MetricDefinition): number {
    return rouAmountValue(this.summary?.metrics?.[def.key]) ?? 0;
  }

  /** The metric as sent: a `{ code, value }` amount for revenue (shown with | rouMoney), a number otherwise. */
  metricAmount(def: MetricDefinition): RouAmount | number | null {
    return this.summary?.metrics?.[def.key] ?? null;
  }

  metricDelta(def: MetricDefinition): FormattedDelta | null {
    if (!def.deltaKey || !this.summary?.metrics) return null;
    return formatDelta(this.summary.metrics[def.deltaKey]);
  }

  get recent(): DashboardRecentBooking[] {
    return this.summary?.recentActivity ?? [];
  }

  statusLabel(code: string | null | undefined): string {
    if (!code) return '';
    const key = STATUS_LABEL_KEYS[code];
    if (!key) return code;
    const text = this.translate.instant(key);
    return text === key ? code : text;
  }

  userLabel(row: DashboardRecentBooking): string {
    return row.userName || row.userPhone || '';
  }

  /** Recent-activity headings in the current language plus the plain-text cell renderers. */
  private buildRecentColumns(): RouCommonTableColumn<DashboardRecentBooking>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renderers: Readonly<Record<string, (row: DashboardRecentBooking) => string>> = {
      pnr: (r) => r.pnr || none(),
      userName: (r) => this.userLabel(r) || none(),
      trainNumber: (r) => [r.trainNumber, r.trainName].filter(Boolean).join(' '),
      from: (r) => `${r.from ?? ''} → ${r.to ?? ''}`,
      amount: (r) => formatTrainMoney(r.amount, this.locale) || none(),
      paymentStatus: (r) => r.paymentStatus ?? '',
      bookingStatus: (r) => this.statusLabel(r.bookingStatus),
    };
    return RECENT_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renderers[c.key] }));
  }

  private bookingPoints(chart: DashboardChart): ChartPoint[] {
    return (chart.bookingTrend ?? []).map((p) => ({ label: p.day, value: p.bookings }));
  }

  private revenuePoints(chart: DashboardChart): ChartPoint[] {
    return (chart.bookingTrend ?? []).map((p) => ({ label: p.day, value: rouAmountValue(p.revenue) ?? 0 }));
  }

  private buildStatus(slices: DashboardStatusSlice[]): void {
    const total = slices.reduce((sum, s) => sum + Math.max(s.value, 0), 0);
    this.donutBackground = donutGradient(slices);
    this.legend = slices.map((s, i) => ({
      name: s.name,
      value: s.value,
      percent: sharePercent(s.value, total),
      color: statusColor(s.name, i),
    }));
  }
}
