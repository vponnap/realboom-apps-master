import { HttpClient } from '@angular/common/http';
import { PLATFORM_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { ChartComponent } from 'ng-apexcharts';
import { of, Subject, throwError } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { APIPath } from '../api-enum';
import { PostService } from '../service/post.service';
import { ThemeService } from '../service/theme.service';
import { SharedModule } from '../shared.module';
import { DashboardGraphComponent } from './dashboard-graph.component';

type Spy = ReturnType<typeof vi.fn>;

describe('DashboardGraphComponent', () => {
  let fixture: ComponentFixture<DashboardGraphComponent>;
  let c: DashboardGraphComponent;
  let post: { doPost: Spy };
  let theme$: Subject<string>;

  async function open(graphId: string, response: unknown = { success: true, responseObject: { data: [1, 2], labels: ['a', 'b'], xaxis: { categories: ['x', 'y'] } } }): Promise<void> {
    theme$ = new Subject<string>();
    post = { doPost: vi.fn(() => of(response)) };
    TestBed.configureTestingModule({
      imports: [SharedModule, TranslateModule.forRoot()],
      providers: [
        { provide: PostService, useValue: post },
        { provide: HttpClient, useValue: {} },
        { provide: ThemeService, useValue: { theme$: theme$.asObservable() } },
      ],
    });
    // the apexcharts engine needs real SVG geometry: the chart component is rendered without creating a chart
    TestBed.overrideComponent(ChartComponent, { add: { providers: [{ provide: PLATFORM_ID, useValue: 'server' }] } });
    fixture = TestBed.createComponent(DashboardGraphComponent);
    c = fixture.componentInstance;
    c.graphId = graphId;
    fixture.detectChanges(false);
    await fixture.whenStable();
  }
  const root = () => fixture.nativeElement as HTMLElement;

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
  });

  describe('data loading', () => {
    it.each([
      ['DASHBOARD_REPORTS_ENGINE', 'REPORTS_BY_SLOTS'],
      ['DASHBOARD_REPORTS_DISTRIBUTION', 'REPORT_TYPE_DISTRIBUTION'],
      ['DASHBOARD_CHANNEL_PERFORMANCE', 'DELIVERY_CHANNEL_PERFORMANCE'],
      ['SOMETHING_ELSE', 'SOMETHING_ELSE'],
    ])('asks the analytics endpoint for the %s graph as %s', async (graphId, graphName) => {
      await open(graphId);
      expect(post.doPost).toHaveBeenCalledWith(APIPath.DASHBOARD_ANALYTICS, { graphName, frequencyEnum: 'LAST_7_DAYS', reportFormat: 'XLSX' });
      expect(c.graphName).toBe(graphName);
      expect(c.chartLabels).toEqual(['a', 'b']);
    });

    it('keeps the x axis of the channel performance graph', async () => {
      await open('DASHBOARD_CHANNEL_PERFORMANCE');
      expect(c.chartXaxis).toEqual({ categories: ['x', 'y'] });
    });

    it('logs and survives a failing analytics call', async () => {
      const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);
      theme$ = new Subject<string>();
      post = { doPost: vi.fn(() => throwError(() => 'down')) };
      TestBed.configureTestingModule({
        imports: [SharedModule, TranslateModule.forRoot()],
        providers: [
          { provide: PostService, useValue: post },
          { provide: HttpClient, useValue: {} },
          { provide: ThemeService, useValue: { theme$: theme$.asObservable() } },
        ],
      });
      fixture = TestBed.createComponent(DashboardGraphComponent);
      fixture.componentInstance.graphId = 'DASHBOARD_REPORTS_ENGINE';
      fixture.detectChanges(false);
      expect(log).toHaveBeenCalledWith('down');
    });
  });

  describe('chart options per graph', () => {
    it('builds the line chart of the reports engine for the light and the dark theme', async () => {
      await open('DASHBOARD_REPORTS_ENGINE');
      theme$.next('light_mode');
      await refresh(fixture);
      expect(c.chart).toBe('LINE_CHART');
      expect(c.lineChartOptions.theme?.mode).toBe('light');
      expect(c.lineChartOptions.series).toEqual([1, 2]);
      expect(root().querySelector('apx-chart')).toBeTruthy();
      theme$.next('dark_mode');
      await refresh(fixture);
      expect(c.lineChartOptions.theme?.mode).toBe('dark');
      expect(c.lineChartOptions.tooltip?.theme).toBe('dark');
      expect(c.chartTitle.text).toBe('reports.dashboard.graphs.reportsEngine');
    });

    it('builds the vertical stacked chart of the channel performance', async () => {
      await open('DASHBOARD_CHANNEL_PERFORMANCE');
      theme$.next('light_mode');
      await refresh(fixture);
      expect(c.chart).toBe('V_STACKED_CHART');
      expect(c.stackedVerticalChartOptions.xaxis).toEqual({ categories: ['x', 'y'] });
      expect(root().querySelector('apx-chart')).toBeTruthy();
    });

    it('builds the pie chart with numeric series and label formatters', async () => {
      await open('DASHBOARD_REPORTS_DISTRIBUTION', { success: true, responseObject: { data: ['3', '4'], labels: ['a', 'b'] } });
      theme$.next('dark_mode');
      await refresh(fixture);
      expect(c.chart).toBe('PIE_CHART');
      expect(c.pieChartOptions.series).toEqual([3, 4]);
      const opts = { w: { globals: { series: [3, 4] } }, seriesIndex: 1 };
      expect((c.pieChartOptions.dataLabels as { formatter: (v: number, o: unknown) => string }).formatter(42.4, opts)).toBe('(42%)');
      expect((c.pieChartOptions.legend as { formatter: (n: string, o: unknown) => string }).formatter('b', opts)).toBe('b: 4');
      expect(root().querySelector('apx-chart')).toBeTruthy();
    });

    it.each([
      ['DASHBOARD_TOP_5_MERCHANTS', 'H_BAR_CHART', 'horizonalbarChartOptions'],
      ['TRANSACTIONS_H_STACKED_CHART', 'H_STACKED_CHART', 'stackedHorizontalChartOptions'],
      ['PAYMENT_PAYMENT_METHOD_PIE_CHART', 'DONUT_CHART', 'donutChartOptions'],
      ['PROCESSORS_SEMI_DONUT_CHART', 'SEMI_DONUT_CHART', 'semidonutChartOptions'],
      ['PAYMENT_POLAR_AREA_CHART', 'POLAR_AREA_CHART', 'polarAreaChartOption'],
      ['PROCESSOR_RADIAL_BAR_CHART', 'RADIAL_BAR_CHART', 'radialBarChartOption'],
      ['CUSTOMER_AVG_TIME_COMPETION', 'DUMBBELL_CHART', 'dumbBellChartOption'],
    ])('builds the options of %s as a %s chart', async (graphId, chart, property) => {
      await open(graphId);
      theme$.next('light_mode');
      await refresh(fixture);
      expect(c.chart).toBe(chart);
      expect((c as unknown as Record<string, { colors?: string[] }>)[property]).toBeDefined();
      theme$.next('dark_mode');
      await refresh(fixture);
      const options = (c as unknown as Record<string, { theme?: { mode: string } }>)[property];
      expect(options.theme?.mode).toBe('dark');
      expect(root().querySelector('apx-chart')).toBeTruthy();
    });

    it('formats the top merchants as rupees', async () => {
      await open('DASHBOARD_TOP_5_MERCHANTS');
      theme$.next('light_mode');
      const dataLabels = c.horizonalbarChartOptions.dataLabels as { formatter: (v: number) => string };
      expect(dataLabels.formatter(1500)).toContain('1,500');
      const tooltip = c.horizonalbarChartOptions.tooltip as { y: { formatter: (v: number) => string } };
      expect(tooltip.y.formatter(2500)).toContain('2,500');
    });

    it('builds the vertical bar and basic stacked options when the chart type is set directly', async () => {
      await open('DASHBOARD_REPORTS_ENGINE');
      const service = c.graphService;
      vi.spyOn(service, 'getChart').mockReturnValue('V_BAR_CHART');
      c.updateChartTheme('light_mode');
      expect(c.barChartOptions.tooltip).toEqual({ enabled: true });
      vi.spyOn(service, 'getChart').mockReturnValue('V_BASIC_STACKED_CHART');
      c.updateChartTheme('dark_mode');
      expect(c.stackedVerticalChartOptions.theme?.mode).toBe('dark');
    });

    it('opens the payments stacked chart on the current year', async () => {
      await open('PAYMENTS_STACKED_CHART');
      theme$.next('light_mode');
      expect(c.filterSelected).toBe('Current Year');
    });
  });

  describe('selectors', () => {
    it('reloads the graph when the period or the report format is changed', async () => {
      await open('DASHBOARD_REPORTS_ENGINE');
      post.doPost.mockClear();
      const selects = fixture.debugElement.queryAll((el) => el.name === 'rou-searchable-select');
      expect(selects.length).toBe(2);
      c.filterSelectedforReportFormat = 'PDF';
      selects[0].triggerEventHandler('ngModelChange', 'PDF');
      c.filterSelected = 'CURRENT_YEAR';
      selects[1].triggerEventHandler('ngModelChange', 'CURRENT_YEAR');
      expect(post.doPost).toHaveBeenCalledTimes(2);
      expect(post.doPost).toHaveBeenLastCalledWith(APIPath.DASHBOARD_ANALYTICS, { graphName: 'REPORTS_BY_SLOTS', frequencyEnum: 'CURRENT_YEAR', reportFormat: 'PDF' });
    });

    it('shows only the period selector for the other graphs', async () => {
      await open('DASHBOARD_REPORTS_DISTRIBUTION');
      expect(fixture.debugElement.queryAll((el) => el.name === 'rou-searchable-select').length).toBe(1);
    });

    it('unsubscribes from the theme when destroyed', async () => {
      await open('DASHBOARD_REPORTS_ENGINE');
      expect(theme$.observed).toBe(true);
      fixture.destroy();
      expect(theme$.observed).toBe(false);
    });

    it('refreshes the chart through the pop/pg selector', async () => {
      await open('DASHBOARD_REPORTS_ENGINE');
      const update = vi.spyOn(c, 'updateChart');
      c.getGraphsWithFilterofPopPg('PG1');
      expect(update).toHaveBeenCalledTimes(1);
    });
  });

  describe('legacy sample data helpers', () => {
    beforeEach(async () => {
      await open('DASHBOARD_REPORTS_ENGINE');
    });

    it('generates random series of the requested size', () => {
      expect(c.generateRandomData(5).length).toBe(5);
      c.generateRandomData(20).forEach((n) => expect(n).toBeGreaterThanOrEqual(10));
      const rising = c.generateRandomIncreasingData(6);
      expect([...rising].sort((a, b) => a - b)).toEqual(rising);
      const ranged = c.generateRandomRangeData(2, [{ min: 5, max: 6 }, { min: 10, max: 12 }]);
      expect(ranged[0]).toBeGreaterThanOrEqual(5);
      expect(ranged[0]).toBeLessThanOrEqual(6);
      expect(ranged[1]).toBeGreaterThanOrEqual(10);
      const effic = c.generateRandomDecreasingDataforPopEfficiency(5);
      expect([...effic].sort((a, b) => b - a)).toEqual(effic);
      const pop = c.generateRandomDecreasingDataforPop(5);
      expect([...pop].sort((a, b) => b - a)).toEqual(pop);
      c.generateStackedRiskFraudRandomData(4).forEach((n) => expect(n).toBeLessThanOrEqual(5));
      c.generateStackedRandomData(4).forEach((n) => expect(n).toBeGreaterThanOrEqual(100));
    });

    it('splits 100 over a list whose first value is the largest share and rejects an empty one', () => {
      for (let i = 0; i < 20; i++) {
        const values = c.generateRandomDecreasingData(4);
        expect(values.reduce((a, b) => a + b, 0)).toBe(100);
        expect(values[0]).toBeGreaterThanOrEqual(85);
      }
      expect(c.generateRandomDecreasingData(1)).toEqual([expect.any(Number)]);
      expect(() => c.generateRandomDecreasingData(0)).toThrow('Size must be at least 1');
    });

    it('maps a period to the number of sample points and offers sample series and categories', () => {
      expect(c.filterXAxis('Last 7 Days')).toBe(7);
      expect(c.filterXAxis('Current Month')).toBe(4);
      expect(c.filterXAxis('Last 30 Days')).toBe(4);
      expect(c.filterXAxis('Current Year')).toBe(6);
      expect(c.filterXAxis('other')).toBe(6);
      expect(c.generateRandomSeriesData().map((s) => s.name)).toEqual(['JIO', 'RealBoom']);
      expect(c.generateCategories()).toEqual(['Asia', 'Europe', 'UK', 'US', 'India']);
    });
  });
});
