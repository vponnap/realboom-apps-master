import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService, rouAmountCode, rouAmountValue } from 'rou-shared-lib';
import { Subscription, merge } from 'rxjs';

import {
  AnalyticsDemographicBucket,
  AnalyticsDemographicsResponse,
  AnalyticsFunnelResponse,
  AnalyticsFunnelStage,
  AnalyticsOpsPerformanceResponse,
  AnalyticsRevenueBreakdown,
  AnalyticsRevenueResponse,
  AnalyticsTimeSeriesResponse,
} from '../shared/models/models';
import { ChartThemeService } from '../shared/services/chart-theme-service';
import { InsightsRange, InsightsService } from '../shared/services/insights-service';
import {
  FUNNEL_STAGE_COLUMNS,
  GATEWAY_HEALTH_EMPTY_KEY,
  INSIGHTS_AGE_BAND_ORDER,
  INSIGHTS_DEFAULT_CURRENCY,
  INSIGHTS_DEFAULT_PRESET_INDEX,
  INSIGHTS_MAX_MOTHER_TONGUES,
  INSIGHTS_MAX_REVIEWERS,
  INSIGHTS_PRESETS,
  INSIGHTS_PRIVILEGES,
  InsightsTab,
  INSIGHTS_I18N,
  INSIGHTS_SERIES_LABEL_KEYS,
  INSIGHTS_TABS,
  InsightsPresetRange,
  InsightsTabId,
  STATE_BALANCE_EMPTY_KEY,
  buildGatewayHealthColumns,
  buildStateBalanceColumns,
  translateColumns,
  formatMinutes,
  funnelDropOff,
  genderSkew,
} from './insights.constants';

/** A chart as the template consumes it - options are rebuilt whenever data or theme changes. */
interface ChartModel {
  /** Translation keys, resolved by the template. */
  titleKey: string;
  hintKey: string;
  series: unknown[];
  chart: unknown;
  xaxis: unknown;
  yaxis: unknown;
  colors: string[];
  stroke?: unknown;
  fill?: unknown;
  plotOptions?: unknown;
  dataLabels: unknown;
  legend: unknown;
  tooltip: unknown;
  grid: unknown;
  labels?: string[];
}

@Component({
  selector: 'app-insights',
  standalone: false,
  templateUrl: './insights.html',
  styleUrl: './insights.scss',
})
export class Insights implements OnInit, OnDestroy {
  readonly tabs = INSIGHTS_TABS;
  readonly presets = INSIGHTS_PRESETS;

  readonly gatewayHealthEmptyKey = GATEWAY_HEALTH_EMPTY_KEY;
  readonly stateBalanceEmptyKey = STATE_BALANCE_EMPTY_KEY;
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly t = (key: string, params?: Record<string, unknown>): string =>
    this.translate.instant(key, params);

  /** Headings are resolved from translation keys, so these are rebuilt on a language change. */
  funnelColumns: RouCommonTableColumn<AnalyticsFunnelStage>[] = [];
  stateBalanceColumns: RouCommonTableColumn<AnalyticsDemographicBucket>[] = [];
  /** Rebuilt with the response's currency whenever revenue data arrives. */
  gatewayHealthColumns: RouCommonTableColumn<AnalyticsRevenueBreakdown>[] = [];
  private gatewayCurrency = INSIGHTS_DEFAULT_CURRENCY;

  activeTab: InsightsTabId = 'trends';
  activePreset: InsightsPresetRange = this.presets[INSIGHTS_DEFAULT_PRESET_INDEX];

  loading = false;
  errorMessage: string | null = null;

  timeSeries: AnalyticsTimeSeriesResponse | null = null;
  funnel: AnalyticsFunnelResponse | null = null;
  opsPerformance: AnalyticsOpsPerformanceResponse | null = null;
  revenue: AnalyticsRevenueResponse | null = null;
  demographics: AnalyticsDemographicsResponse | null = null;

  charts: Record<string, ChartModel | null> = {};

  private themeSubscription?: Subscription;
  private languageSubscription?: Subscription;

  constructor(
    private readonly insights: InsightsService,
    private readonly chartTheme: ChartThemeService,
  ) {}

  /** Tabs whose analytics endpoint the user may call; a tab without access never loads or shows. */
  get visibleTabs(): InsightsTab[] {
    return this.tabs.filter((tab) => this.access.can(tab.privileges));
  }

  ngOnInit(): void {
    const visible = this.visibleTabs;
    if (visible.length && !visible.some((tab) => tab.id === this.activeTab)) {
      this.activeTab = visible[0].id;
    }
    // Colours come from live CSS variables, so a palette or dark-mode switch has to rebuild
    // the options objects - Apex will not re-read them on its own.
    this.themeSubscription = this.chartTheme.changes.subscribe(() => this.rebuildCharts());
    this.rebuildColumns();
    this.languageSubscription = merge(this.translate.onLangChange, this.translate.onTranslationChange).subscribe(() => {
      this.rebuildColumns();
      this.rebuildCharts();
    });
    this.load();
  }

  ngOnDestroy(): void {
    this.themeSubscription?.unsubscribe();
    this.languageSubscription?.unsubscribe();
  }

  private rebuildColumns(): void {
    this.funnelColumns = translateColumns(FUNNEL_STAGE_COLUMNS, this.t);
    this.stateBalanceColumns = translateColumns(buildStateBalanceColumns(this.t), this.t);
    this.gatewayHealthColumns = translateColumns(buildGatewayHealthColumns(this.gatewayCurrency), this.t);
  }

  selectPreset(preset: InsightsPresetRange): void {
    if (preset === this.activePreset) return;
    this.activePreset = preset;
    this.load();
  }

  get range(): InsightsRange {
    const to = new Date();
    const from = new Date(to.getTime() - this.activePreset.days * 24 * 60 * 60 * 1000);
    return { from, to };
  }

  load(): void {
    this.loading = true;
    this.errorMessage = null;
    const range = this.range;

    // One load fills every tab: switching tabs is then instant, and the four calls are all
    // read-only aggregates that the API is happy to serve together.
    const can = (code: string) => this.access.can(code);
    let outstanding = [
      INSIGHTS_PRIVILEGES.timeSeries,
      INSIGHTS_PRIVILEGES.funnel,
      INSIGHTS_PRIVILEGES.opsPerformance,
      INSIGHTS_PRIVILEGES.revenue,
      INSIGHTS_PRIVILEGES.demographics,
    ].filter(can).length;
    if (outstanding === 0) {
      this.loading = false;
      this.rebuildCharts();
      return;
    }
    const settle = () => {
      outstanding -= 1;
      if (outstanding === 0) {
        this.loading = false;
        this.rebuildCharts();
      }
    };
    const fail = () => {
      this.errorMessage = this.t(`${INSIGHTS_I18N}errors.load`);
      settle();
    };

    if (can(INSIGHTS_PRIVILEGES.timeSeries)) this.insights.timeSeries(range, this.activePreset.interval).subscribe({
      next: (result) => {
        this.timeSeries = result;
        settle();
      },
      error: fail,
    });
    if (can(INSIGHTS_PRIVILEGES.funnel)) this.insights.funnel(range).subscribe({
      next: (result) => {
        this.funnel = result;
        settle();
      },
      error: fail,
    });
    if (can(INSIGHTS_PRIVILEGES.opsPerformance)) this.insights.opsPerformance(range).subscribe({
      next: (result) => {
        this.opsPerformance = result;
        settle();
      },
      error: fail,
    });
    if (can(INSIGHTS_PRIVILEGES.revenue)) this.insights.revenue(range).subscribe({
      next: (result) => {
        this.revenue = result;
        this.gatewayCurrency = rouAmountCode(result.grossCollected, INSIGHTS_DEFAULT_CURRENCY);
        this.rebuildColumns();
        settle();
      },
      error: fail,
    });
    if (can(INSIGHTS_PRIVILEGES.demographics)) this.insights.demographics().subscribe({
      next: (result) => {
        this.demographics = result;
        settle();
      },
      error: fail,
    });
  }

  // ---------------------------------------------------------------- chart building

  private rebuildCharts(): void {
    this.charts = {
      growth: this.growthChart(),
      moderation: this.moderationChart(),
      engagement: this.engagementChart(),
      funnel: this.funnelChart(),
      reviewers: this.reviewersChart(),
      revenueTrend: this.revenueTrendChart(),
      gateway: this.gatewayChart(),
      product: this.productChart(),
      ageGender: this.ageGenderChart(),
      cities: this.citiesChart(),
      language: this.languageChart(),
    };
  }

  private axisLabels(): string[] {
    if (!this.timeSeries) return [];
    const monthly = this.timeSeries.interval === 'MONTH';
    return this.timeSeries.buckets.map((iso) => {
      const date = new Date(iso);
      return monthly
        ? date.toLocaleDateString(undefined, { month: 'short', year: '2-digit' })
        : date.toLocaleDateString(undefined, { day: 'numeric', month: 'short' });
    });
  }

  private seriesName(key: string): string {
    const labelKey = INSIGHTS_SERIES_LABEL_KEYS[key];
    return labelKey ? this.t(labelKey) : key;
  }

  private seriesFor(keys: string[]): { name: string; data: number[] }[] {
    if (!this.timeSeries) return [];
    return keys
      .map((key) => this.timeSeries!.series.find((s) => s.key === key))
      .filter((s): s is NonNullable<typeof s> => !!s)
      .map((s) => ({ name: this.seriesName(s.key), data: s.values.map((value) => rouAmountValue(value) ?? 0) }));
  }

  /**
   * Horizontal bar charts have to grow with their rows. A fixed height turns one gateway or one
   * city into a single slab filling the whole card, and twelve cities into an unreadable stack.
   */
  private rowChartHeight(rowCount: number): number {
    return Math.min(Math.max(rowCount * 38 + 96, 190), 460);
  }

  /** Few categories should stay slim rather than expanding into blocks the width of the card. */
  private barThickness(count: number): string {
    if (count <= 2) return '26%';
    if (count <= 4) return '42%';
    return '60%';
  }

  private lineChart(chartKey: string, keys: string[], height = 300): ChartModel | null {
    if (!this.timeSeries) return null;
    return {
      titleKey: `${INSIGHTS_I18N}charts.${chartKey}.title`,
      hintKey: `${INSIGHTS_I18N}charts.${chartKey}.hint`,
      series: this.seriesFor(keys),
      chart: this.chartTheme.baseChart('area', height),
      xaxis: this.chartTheme.categoryAxis(this.axisLabels()),
      yaxis: this.chartTheme.valueAxis(),
      colors: this.chartTheme.seriesColors,
      stroke: { curve: 'smooth', width: 2 },
      // A light gradient keeps overlapping series readable where a solid fill would not.
      fill: { type: 'gradient', gradient: { opacityFrom: 0.35, opacityTo: 0.05 } },
      dataLabels: this.chartTheme.dataLabels(false),
      legend: this.chartTheme.legend(),
      tooltip: this.chartTheme.tooltip(),
      grid: this.chartTheme.grid(),
    };
  }

  private growthChart(): ChartModel | null {
    return this.lineChart('growth', ['signups', 'profilesCreated']);
  }

  private moderationChart(): ChartModel | null {
    if (!this.timeSeries) return null;
    return {
      titleKey: `${INSIGHTS_I18N}charts.moderation.title`,
      hintKey: `${INSIGHTS_I18N}charts.moderation.hint`,
      series: this.seriesFor(['profilesApproved', 'profilesRejected', 'reportsRaised']),
      chart: { ...this.chartTheme.baseChart('bar', 300), stacked: true },
      xaxis: this.chartTheme.categoryAxis(this.axisLabels()),
      yaxis: this.chartTheme.valueAxis(),
      colors: [this.chartTheme.positiveColor, this.chartTheme.negativeColor, this.chartTheme.seriesColors[1]],
      plotOptions: {
        bar: { columnWidth: this.barThickness(this.timeSeries.buckets.length), borderRadius: 3 },
      },
      dataLabels: this.chartTheme.dataLabels(false),
      legend: this.chartTheme.legend(),
      tooltip: this.chartTheme.tooltip(),
      grid: this.chartTheme.grid(),
    };
  }

  private engagementChart(): ChartModel | null {
    return this.lineChart('engagement', ['interestsSent', 'mutualMatches', 'messagesSent']);
  }

  private funnelChart(): ChartModel | null {
    if (!this.funnel) return null;
    return {
      titleKey: `${INSIGHTS_I18N}charts.funnel.title`,
      hintKey: `${INSIGHTS_I18N}charts.funnel.hint`,
      series: [{ name: this.t(`${INSIGHTS_I18N}seriesNames.members`), data: this.funnel.stages.map((stage) => stage.count) }],
      chart: this.chartTheme.baseChart('bar', this.rowChartHeight(this.funnel.stages.length), false),
      xaxis: this.chartTheme.categoryAxis(this.funnel.stages.map((stage) => stage.label)),
      yaxis: this.chartTheme.valueAxis(),
      colors: [this.chartTheme.seriesColors[0]],
      plotOptions: {
        bar: {
          horizontal: true,
          borderRadius: 4,
          barHeight: this.barThickness(this.funnel.stages.length),
          distributed: true,
        },
      },
      dataLabels: { ...(this.chartTheme.dataLabels(true) as object), textAnchor: 'start' },
      legend: { show: false },
      tooltip: this.chartTheme.tooltip(),
      grid: this.chartTheme.grid(),
    };
  }

  private reviewersChart(): ChartModel | null {
    if (!this.opsPerformance || this.opsPerformance.reviewers.length === 0) return null;
    const reviewers = this.opsPerformance.reviewers.slice(0, INSIGHTS_MAX_REVIEWERS);
    return {
      titleKey: `${INSIGHTS_I18N}charts.reviewers.title`,
      hintKey: `${INSIGHTS_I18N}charts.reviewers.hint`,
      series: [
        { name: this.t(`${INSIGHTS_I18N}seriesNames.profilesApproved`), data: reviewers.map((r) => r.profilesApproved) },
        { name: this.t(`${INSIGHTS_I18N}seriesNames.profilesRejected`), data: reviewers.map((r) => r.profilesRejected) },
        { name: this.t(`${INSIGHTS_I18N}seriesNames.reportsActioned`), data: reviewers.map((r) => r.reportsActioned) },
        { name: this.t(`${INSIGHTS_I18N}seriesNames.reportsDismissed`), data: reviewers.map((r) => r.reportsDismissed) },
        { name: this.t(`${INSIGHTS_I18N}seriesNames.successStories`), data: reviewers.map((r) => r.successStoriesReviewed) },
        { name: this.t(`${INSIGHTS_I18N}seriesNames.paymentActions`), data: reviewers.map((r) => r.paymentInterventions) },
      ],
      chart: {
        ...this.chartTheme.baseChart('bar', this.rowChartHeight(reviewers.length), false),
        stacked: true,
      },
      xaxis: this.chartTheme.categoryAxis(reviewers.map((r) => r.email)),
      yaxis: this.chartTheme.valueAxis(),
      colors: this.chartTheme.seriesColors,
      plotOptions: {
        bar: { horizontal: true, borderRadius: 3, barHeight: this.barThickness(reviewers.length) },
      },
      dataLabels: this.chartTheme.dataLabels(false),
      legend: this.chartTheme.legend(),
      tooltip: this.chartTheme.tooltip(),
      grid: this.chartTheme.grid(),
    };
  }

  private revenueTrendChart(): ChartModel | null {
    if (!this.timeSeries) return null;
    return {
      titleKey: `${INSIGHTS_I18N}charts.revenueTrend.title`,
      hintKey: `${INSIGHTS_I18N}charts.revenueTrend.hint`,
      series: this.seriesFor(['revenueGross', 'refunds']),
      chart: this.chartTheme.baseChart('area', 300),
      xaxis: this.chartTheme.categoryAxis(this.axisLabels()),
      yaxis: this.chartTheme.valueAxis(this.gatewayCurrency),
      colors: [this.chartTheme.positiveColor, this.chartTheme.negativeColor],
      stroke: { curve: 'smooth', width: 2 },
      fill: { type: 'gradient', gradient: { opacityFrom: 0.35, opacityTo: 0.05 } },
      dataLabels: this.chartTheme.dataLabels(false),
      legend: this.chartTheme.legend(),
      tooltip: this.chartTheme.tooltip(),
      grid: this.chartTheme.grid(),
    };
  }

  private breakdownChart(
    chartKey: string,
    rows: AnalyticsRevenueBreakdown[] | undefined,
  ): ChartModel | null {
    if (!rows || rows.length === 0) return null;
    return {
      titleKey: `${INSIGHTS_I18N}charts.${chartKey}.title`,
      hintKey: `${INSIGHTS_I18N}charts.${chartKey}.hint`,
      series: [
        { name: this.t(`${INSIGHTS_I18N}seriesNames.gross`), data: rows.map((row) => rouAmountValue(row.gross) ?? 0) },
        { name: this.t(`${INSIGHTS_I18N}seriesNames.net`), data: rows.map((row) => rouAmountValue(row.net) ?? 0) },
      ],
      chart: this.chartTheme.baseChart('bar', 280, false),
      xaxis: this.chartTheme.categoryAxis(rows.map((row) => row.key)),
      yaxis: this.chartTheme.valueAxis(),
      colors: [this.chartTheme.seriesColors[0], this.chartTheme.positiveColor],
      plotOptions: { bar: { columnWidth: this.barThickness(rows.length), borderRadius: 4 } },
      dataLabels: this.chartTheme.dataLabels(false),
      legend: this.chartTheme.legend(),
      tooltip: this.chartTheme.tooltip(),
      grid: this.chartTheme.grid(),
    };
  }

  private gatewayChart(): ChartModel | null {
    return this.breakdownChart('byGateway', this.revenue?.byGateway);
  }

  private productChart(): ChartModel | null {
    return this.breakdownChart('byProduct', this.revenue?.byProductType);
  }

  private ageGenderChart(): ChartModel | null {
    if (!this.demographics || this.demographics.byAgeBand.length === 0) return null;
    const bands = [...this.demographics.byAgeBand].sort(
      (a, b) => INSIGHTS_AGE_BAND_ORDER.indexOf(a.key) - INSIGHTS_AGE_BAND_ORDER.indexOf(b.key),
    );
    return {
      titleKey: `${INSIGHTS_I18N}charts.ageGender.title`,
      hintKey: `${INSIGHTS_I18N}charts.ageGender.hint`,
      series: [
        { name: this.t(`${INSIGHTS_I18N}seriesNames.men`), data: bands.map((band) => band.male) },
        { name: this.t(`${INSIGHTS_I18N}seriesNames.women`), data: bands.map((band) => band.female) },
      ],
      chart: this.chartTheme.baseChart('bar', 300, false),
      xaxis: this.chartTheme.categoryAxis(bands.map((band) => band.key)),
      yaxis: this.chartTheme.valueAxis(),
      colors: [this.chartTheme.seriesColors[2], this.chartTheme.seriesColors[1]],
      plotOptions: { bar: { columnWidth: this.barThickness(bands.length), borderRadius: 3 } },
      dataLabels: this.chartTheme.dataLabels(false),
      legend: this.chartTheme.legend(),
      tooltip: this.chartTheme.tooltip(),
      grid: this.chartTheme.grid(),
    };
  }

  private citiesChart(): ChartModel | null {
    const cities = this.demographics?.topCities;
    if (!cities || cities.length === 0) return null;
    return {
      titleKey: `${INSIGHTS_I18N}charts.cities.title`,
      hintKey: `${INSIGHTS_I18N}charts.cities.hint`,
      series: [
        { name: this.t(`${INSIGHTS_I18N}seriesNames.men`), data: cities.map((city) => city.male) },
        { name: this.t(`${INSIGHTS_I18N}seriesNames.women`), data: cities.map((city) => city.female) },
      ],
      chart: {
        ...this.chartTheme.baseChart('bar', this.rowChartHeight(cities.length), false),
        stacked: true,
      },
      xaxis: this.chartTheme.categoryAxis(cities.map((city) => city.key)),
      yaxis: this.chartTheme.valueAxis(),
      colors: [this.chartTheme.seriesColors[2], this.chartTheme.seriesColors[1]],
      plotOptions: {
        bar: { horizontal: true, borderRadius: 3, barHeight: this.barThickness(cities.length) },
      },
      dataLabels: this.chartTheme.dataLabels(false),
      legend: this.chartTheme.legend(),
      tooltip: this.chartTheme.tooltip(),
      grid: this.chartTheme.grid(),
    };
  }

  private languageChart(): ChartModel | null {
    const tongues = this.demographics?.byMotherTongue?.slice(0, INSIGHTS_MAX_MOTHER_TONGUES);
    if (!tongues || tongues.length === 0) return null;
    return {
      titleKey: `${INSIGHTS_I18N}charts.language.title`,
      hintKey: `${INSIGHTS_I18N}charts.language.hint`,
      series: tongues.map((row) => row.total),
      chart: this.chartTheme.baseChart('donut', 300, false),
      labels: tongues.map((row) => row.key),
      xaxis: {},
      yaxis: {},
      colors: this.chartTheme.seriesColors,
      dataLabels: this.chartTheme.dataLabels(true),
      legend: { ...(this.chartTheme.legend() as object), position: 'bottom', horizontalAlign: 'center' },
      tooltip: { theme: this.chartTheme.isDark ? 'dark' : 'light' },
      grid: this.chartTheme.grid(),
      plotOptions: { pie: { donut: { size: '62%' } } },
    };
  }

  // ---------------------------------------------------------------- template helpers

  formatMinutes(minutes: number | null): string {
    return formatMinutes(minutes, this.t);
  }

  dropOff(stageIndex: number): number | null {
    return funnelDropOff(this.funnel?.stages[stageIndex]);
  }

  genderSkew(bucket: AnalyticsDemographicBucket): string {
    return genderSkew(bucket, this.t);
  }
}
