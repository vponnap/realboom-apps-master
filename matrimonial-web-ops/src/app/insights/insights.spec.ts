import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { Insights } from './insights';
import {
  AnalyticsDemographicsResponse,
  AnalyticsFunnelResponse,
  AnalyticsOpsPerformanceResponse,
  AnalyticsRevenueResponse,
  AnalyticsTimeSeriesResponse,
} from '../shared/models/models';
import { ChartThemeService } from '../shared/services/chart-theme-service';
import { InsightsService } from '../shared/services/insights-service';
import enBundle from '../../assets/i18n/en.json';

describe('Insights', () => {
  let themeChanges: Subject<unknown>;
  let insightsService: Record<string, ReturnType<typeof vi.fn>>;
  let fixture: ComponentFixture<Insights> | null = null;
  let allowed: Set<string> | null;

  const timeSeries: AnalyticsTimeSeriesResponse = {
    interval: 'DAY',
    from: '2026-01-05T00:00:00Z',
    to: '2026-01-08T00:00:00Z',
    buckets: ['2026-01-05T00:00:00Z', '2026-01-06T00:00:00Z', '2026-01-07T00:00:00Z'],
    series: [
      { key: 'signups', unit: 'COUNT', values: [3, 0, 5] },
      { key: 'profilesCreated', unit: 'COUNT', values: [2, 0, 4] },
      { key: 'revenueGross', unit: 'MONEY', values: [1000, 0, 2500] },
      { key: 'refunds', unit: 'MONEY', values: [0, 0, 400] },
    ],
  };

  const funnel: AnalyticsFunnelResponse = {
    from: timeSeries.from,
    to: timeSeries.to,
    stages: [
      { key: 'signedUp', label: 'Signed up', count: 100, conversionFromPrevious: null, conversionFromStart: 100 },
      { key: 'createdProfile', label: 'Created a profile', count: 60, conversionFromPrevious: 60, conversionFromStart: 60 },
      { key: 'approved', label: 'Profile approved', count: 20, conversionFromPrevious: 33.3, conversionFromStart: 20 },
    ],
  };

  const opsPerformance: AnalyticsOpsPerformanceResponse = {
    from: timeSeries.from,
    to: timeSeries.to,
    reviewers: [
      {
        opsUserId: 'ops-a',
        email: 'ops-a@example.com',
        profilesApproved: 5,
        profilesRejected: 1,
        reportsActioned: 2,
        reportsDismissed: 0,
        successStoriesReviewed: 0,
        paymentInterventions: 1,
        totalDecisions: 9,
      },
    ],
    queues: [
      { key: 'profileReview', label: 'Profile review', pending: 4, oldestPendingSince: timeSeries.from, medianDecisionMinutes: 200 },
      { key: 'reports', label: 'Reports', pending: 0, oldestPendingSince: null, medianDecisionMinutes: null },
    ],
  };

  const revenue: AnalyticsRevenueResponse = {
    from: timeSeries.from,
    to: timeSeries.to,
    grossCollected: { code: 'INR', value: 3500 },
    totalRefunded: { code: 'INR', value: 400 },
    netCollected: { code: 'INR', value: 3100 },
    succeededCount: 2,
    averageTransactionValue: { code: 'INR', value: 1750 },
    byGateway: [{ key: 'RAZORPAY', gross: { code: 'INR', value: 3500 }, refunded: { code: 'INR', value: 400 }, net: { code: 'INR', value: 3100 }, succeeded: 2, failed: 1, successRate: 66.7 }],
    byProductType: [{ key: 'SUBSCRIPTION', gross: { code: 'INR', value: 3500 }, refunded: { code: 'INR', value: 400 }, net: { code: 'INR', value: 3100 }, succeeded: 2, failed: 0, successRate: 100 }],
    activeSubscriptions: 12,
    subscriptionsExpiringIn30Days: 3,
  };

  const demographics: AnalyticsDemographicsResponse = {
    approvedProfiles: 9,
    byGender: [{ key: 'MALE', total: 6, male: 6, female: 0 }],
    byAgeBand: [
      { key: '31-35', total: 2, male: 2, female: 0 },
      { key: '21-25', total: 4, male: 2, female: 2 },
      { key: '26-30', total: 3, male: 2, female: 1 },
    ],
    byMaritalStatus: [],
    byReligion: [],
    byMotherTongue: [{ key: 'Telugu', total: 7, male: 5, female: 2 }],
    byEducation: [],
    byState: [{ key: 'Telangana', total: 9, male: 6, female: 3 }],
    topCities: [{ key: 'Hyderabad', total: 9, male: 6, female: 3 }],
  };

  beforeEach(async () => {
    themeChanges = new Subject<unknown>();
    allowed = null; // null = every privilege
    insightsService = {
      timeSeries: vi.fn().mockReturnValue(of(timeSeries)),
      funnel: vi.fn().mockReturnValue(of(funnel)),
      opsPerformance: vi.fn().mockReturnValue(of(opsPerformance)),
      revenue: vi.fn().mockReturnValue(of(revenue)),
      demographics: vi.fn().mockReturnValue(of(demographics)),
    };

    await TestBed.configureTestingModule({
      declarations: [Insights],
      imports: [TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        {
          provide: RouPrivilegeAccessService,
          useValue: {
            can: (codes: string | readonly string[]) =>
              allowed === null || [codes].flat().some((code) => allowed!.has(code)),
          },
        },
        { provide: InsightsService, useValue: insightsService },
        {
          provide: ChartThemeService,
          useValue: {
            changes: themeChanges.asObservable(),
            isDark: false,
            seriesColors: ['#a', '#b', '#c', '#d', '#e', '#f', '#g', '#h'],
            positiveColor: '#0f0',
            negativeColor: '#f00',
            textColor: '#333',
            gridColor: '#eee',
            baseChart: (type: string, height: number) => ({ type, height }),
            grid: () => ({}),
            legend: () => ({}),
            dataLabels: (show: boolean) => ({ enabled: show }),
            tooltip: () => ({}),
            categoryAxis: (categories: string[]) => ({ categories }),
            valueAxis: () => ({}),
            compactNumber: (v: number) => `${v}`,
          },
        },
      ],
    }).compileComponents();

    // Nothing loads the bundles in a unit test, so register the English fragment directly.
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', enBundle, true);
    translate.use('en');
  });

  afterEach(() => fixture?.destroy());

  function create(): Insights {
    fixture?.destroy();
    fixture = TestBed.createComponent(Insights);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads every tab in one pass so switching tabs needs no further requests', () => {
    create();

    expect(insightsService['timeSeries']).toHaveBeenCalledTimes(1);
    expect(insightsService['funnel']).toHaveBeenCalledTimes(1);
    expect(insightsService['opsPerformance']).toHaveBeenCalledTimes(1);
    expect(insightsService['revenue']).toHaveBeenCalledTimes(1);
    expect(insightsService['demographics']).toHaveBeenCalledTimes(1);
  });

  it('only calls the analytics endpoints the user holds, and hides tabs without access', () => {
    allowed = new Set(['MATRIMONY_ANALYTICS_REVENUE_READ']);
    const component = create();

    expect(insightsService['revenue']).toHaveBeenCalledTimes(1);
    expect(insightsService['timeSeries']).not.toHaveBeenCalled();
    expect(insightsService['funnel']).not.toHaveBeenCalled();
    expect(insightsService['opsPerformance']).not.toHaveBeenCalled();
    expect(insightsService['demographics']).not.toHaveBeenCalled();
    expect(component.visibleTabs.map((tab) => tab.id)).toEqual(['revenue']);
    expect(component.activeTab).toBe('revenue');
    expect(component.loading).toBe(false);
  });

  it('makes no analytics call when the user holds none', () => {
    allowed = new Set();
    const component = create();

    expect(insightsService['timeSeries']).not.toHaveBeenCalled();
    expect(component.visibleTabs).toEqual([]);
    expect(component.loading).toBe(false);
  });

  it('defaults to 30 days of daily buckets', () => {
    const component = create();

    expect(component.activePreset.days).toBe(30);
    expect(insightsService['timeSeries']).toHaveBeenCalledWith(expect.anything(), 'DAY');
  });

  it('coarsens the bucket size on wider ranges, because daily bars stop being readable', () => {
    const component = create();
    insightsService['timeSeries'].mockClear();

    component.selectPreset(component.presets[3]);

    expect(component.activePreset.days).toBe(365);
    expect(insightsService['timeSeries']).toHaveBeenCalledWith(expect.anything(), 'MONTH');
  });

  it('does not re-fetch when the already-selected preset is clicked again', () => {
    const component = create();
    insightsService['timeSeries'].mockClear();

    component.selectPreset(component.activePreset);

    expect(insightsService['timeSeries']).not.toHaveBeenCalled();
  });

  it('builds each chart from the shared axis the API returned', () => {
    const component = create();

    const growth = component.charts['growth']!;
    expect(growth).toBeTruthy();
    expect((growth.series as { name: string; data: number[] }[])[0]).toEqual({
      name: 'Sign-ups',
      data: [3, 0, 5],
    });
    expect((growth.xaxis as { categories: string[] }).categories).toHaveLength(3);
  });

  it('charts and tabulates gateway money from the { code, value } amounts', () => {
    const component = create();

    const gateway = component.charts['gateway']!;
    expect((gateway.series as { name: string; data: number[] }[]).map((s) => s.data)).toEqual([[3500], [3100]]);
    const net = component.gatewayHealthColumns.find((column) => column.key === 'net')!;
    expect(net.render!(revenue.byGateway[0])).toBe('₹3,100.00');
  });

  it('rebuilds charts when the theme changes, since colours come from live CSS variables', () => {
    const component = create();
    const before = component.charts['growth'];

    themeChanges.next('dark');

    expect(component.charts['growth']).not.toBe(before);
  });

  it('orders age bands by age, not by the volume ordering the API returns', () => {
    const component = create();

    const bands = (component.charts['ageGender']!.xaxis as { categories: string[] }).categories;
    expect(bands).toEqual(['21-25', '26-30', '31-35']);
  });

  it('leaves a chart null rather than rendering an empty frame when there is no data', async () => {
    insightsService['opsPerformance'].mockReturnValue(
      of({ ...opsPerformance, reviewers: [] } as AnalyticsOpsPerformanceResponse),
    );
    const component = create();

    expect(component.charts['reviewers']).toBeNull();
  });

  it('reports drop-off as the complement of the conversion into each stage', () => {
    const component = create();

    expect(component.dropOff(0)).toBeNull();
    expect(component.dropOff(1)).toBe(40);
    expect(component.dropOff(2)).toBe(66.7);
  });

  it('formats decision times as hours and days, and an absent median as a dash', () => {
    const component = create();

    expect(component.formatMinutes(null)).toBe('—');
    expect(component.formatMinutes(45)).toBe('45m');
    expect(component.formatMinutes(200)).toBe('3h 20m');
    expect(component.formatMinutes(3000)).toBe('2d 2h');
  });

  it('states the gender balance as a ratio, and says so plainly when there are no women', () => {
    const component = create();

    expect(component.genderSkew({ key: 'x', total: 9, male: 6, female: 3 })).toBe('2.0 men per woman');
    expect(component.genderSkew({ key: 'x', total: 4, male: 4, female: 0 })).toBe('4 men, no women');
    expect(component.genderSkew({ key: 'x', total: 0, male: 0, female: 0 })).toBe('—');
  });

  it('surfaces one error message when a call fails, and stops the loading state', () => {
    insightsService['revenue'].mockReturnValue(throwError(() => new Error('boom')));
    const component = create();

    expect(component.errorMessage).toBe('Could not load insights. Try again.');
    expect(component.loading).toBe(false);
  });

  it('grows a horizontal chart with its rows instead of using one fixed height', () => {
    const component = create();

    // 12 cities must not be crushed into the same box as one city.
    const oneCity = (component.charts['cities']!.chart as { height: number }).height;

    insightsService['demographics'].mockReturnValue(
      of({
        ...demographics,
        topCities: Array.from({ length: 12 }, (_, i) => ({
          key: `City ${i}`,
          total: 3,
          male: 2,
          female: 1,
        })),
      }),
    );
    const many = create();
    const manyCities = (many.charts['cities']!.chart as { height: number }).height;

    expect(manyCities).toBeGreaterThan(oneCity);
    expect(oneCity).toBeGreaterThanOrEqual(190);
    expect(manyCities).toBeLessThanOrEqual(460);
  });

  it('keeps bars slim when there are only one or two categories', () => {
    const component = create();

    // One gateway: a 60% bar would render as a slab across the whole card.
    const gateway = component.charts['gateway']!.plotOptions as { bar: { columnWidth: string } };
    expect(gateway.bar.columnWidth).toBe('26%');

    // Three age bands sit in the middle band.
    const age = component.charts['ageGender']!.plotOptions as { bar: { columnWidth: string } };
    expect(age.bar.columnWidth).toBe('42%');
  });
});
