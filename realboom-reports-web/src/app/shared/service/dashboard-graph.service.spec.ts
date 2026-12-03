import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { DashboardGraphService } from './dashboard-graph.service';

describe('DashboardGraphService', () => {
  let service: DashboardGraphService;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [{ provide: HttpClient, useValue: {} }] });
    service = TestBed.inject(DashboardGraphService);
  });

  describe('getChart', () => {
    it.each([
      ['DASHBOARD_REPORTS_ENGINE', 'LINE_CHART'],
      ['DASHBOARD_CHANNEL_PERFORMANCE', 'V_STACKED_CHART'],
      ['DASHBOARD_REPORTS_DISTRIBUTION', 'PIE_CHART'],
      ['PAYMENT_POLAR_AREA_CHART', 'POLAR_AREA_CHART'],
      ['PAYMENT_PAYMENT_METHOD_PIE_CHART', 'DONUT_CHART'],
      ['PROCESSORS_SEMI_DONUT_CHART', 'SEMI_DONUT_CHART'],
      ['PROCESSOR_RADIAL_BAR_CHART', 'RADIAL_BAR_CHART'],
      ['DASHBOARD_TOP_5_MERCHANTS', 'H_BAR_CHART'],
      ['TRANSACTIONS_H_STACKED_CHART', 'H_STACKED_CHART'],
      ['CUSTOMER_AVG_TIME_COMPETION', 'DUMBBELL_CHART'],
    ])('maps %s to %s', (id, expected) => {
      expect(service.getChart(id)).toBe(expected);
    });

    it('returns nothing for an unknown graph', () => {
      expect(service.getChart('UNKNOWN')).toBeUndefined();
    });
  });

  describe('getChartType', () => {
    it.each([
      ['DASHBOARD_REPORTS_ENGINE', 'area'],
      ['OVERVIEW_CUSTOMER_VISITS', 'line'],
      ['OVERVIEW_TRANSACTIONS', 'polarArea'],
      ['PAYMENTS_STACKED_CHART', 'bar'],
      ['PAYMENTS_REGION_WISE', 'bar'],
      ['PROCESSOR_RADIAL_BAR_CHART', 'radialBar'],
      ['DASHBOARD_TOP_5_MERCHANTS', 'bar'],
      ['TRANSACTIONS_H_STACKED_CHART', 'bar'],
      ['DASHBOARD_REPORTS_DISTRIBUTION', 'pie'],
      ['PAYMENT_PAYMENT_METHOD_PIE_CHART', 'donut'],
      ['PROCESSORS_SEMI_DONUT_CHART', 'donut'],
      ['CUSTOMER_AVG_TIME_COMPETION', 'rangeBar'],
    ])('gives %s the apex chart type %s', (id, type) => {
      expect(service.getChartType(id).type).toBe(type);
    });

    it('stacks the stacked charts and lays the region chart out horizontally', () => {
      expect(service.getChartType('PAYMENTS_STACKED_CHART').stacked).toBe(true);
      expect(service.getChartType('PAYMENTS_REGION_WISE').plotOptions.bar.horizontal).toBe(true);
      expect(service.getChartType('TRANSACTIONS_H_STACKED_CHART').plotOptions.bar.horizontal).toBe(true);
    });

    it('gives the stacked vertical and channel charts column plot options without a type', () => {
      expect(service.getChartType('DASHBOARD_V_STACKED_CHART').plotOptions.bar.columnWidth).toBe('55%');
      const channel = service.getChartType('DASHBOARD_CHANNEL_PERFORMANCE');
      expect(channel.toolbar.show).toBe(false);
      expect(channel.plotOptions.bar.horizontal).toBe(false);
    });

    it('returns nothing for an unknown graph', () => {
      expect(service.getChartType('UNKNOWN')).toBeUndefined();
    });
  });

  describe('getGraphTitle', () => {
    it.each([
      ['DASHBOARD_REPORTS_ENGINE', 'reports.dashboard.graphs.reportsEngine'],
      ['DASHBOARD_REPORTS_DISTRIBUTION', 'reports.dashboard.graphs.reportTypeDistribution'],
      ['DASHBOARD_CHANNEL_PERFORMANCE', 'reports.dashboard.graphs.deliveryChannelPerformance'],
    ])('titles %s with the translation key %s', (id, key) => {
      expect(service.getGraphTitle(id)).toEqual({ text: key, align: 'center' });
    });

    it('has no title for an unknown graph', () => {
      expect(service.getGraphTitle('UNKNOWN')).toBeUndefined();
    });
  });

  describe('getxAxis and filterXAxis', () => {
    it('uses the period categories for the period based charts', () => {
      ['TRANSACTIONS_FAILED', 'PROCESSOR_COST_OPTIMIZATIONLINE_CHART', 'TRANSACTION_STATUS', 'PAYMENTS_STACKED_CHART', 'PAYMENTS_H_BAR_CHART', 'USER_EXPERIENCE_V_BAR_CHART', 'TRANSACTIONS_V_STACKED_CHART'].forEach((id) => {
        expect(service.getxAxis(id, 'Last 7 Days').categories).toEqual(['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']);
      });
    });

    it('maps each period to its categories', () => {
      expect(service.filterXAxis('Current Month').categories).toEqual(['Week1', 'Week2', 'Week3', 'Week4']);
      expect(service.filterXAxis('Last 30 Days').categories).toEqual(['Week1', 'Week2', 'Week3', 'Week4']);
      expect(service.filterXAxis('Current Year').categories.length).toBe(12);
      expect(service.filterXAxis('anything else').categories.length).toBe(12);
    });

    it.each([
      ['PAYMENTS_SETTLEMENT_TYPE_LINE_CHART', ['Real time', 'T+0', 'T+1', 'T+2', 'Other']],
      ['PAYMENTS_SETTLEMENT_TYPE', ['Real time', 'T+0', 'T+1', 'T+2', 'Other']],
      ['PAYMENT_SETTLEMENT_CYCLE', ['Real time', 'T+0', 'T+1', 'T+2', 'Other']],
      ['OVERVIEW_ROUTING_ANALYSIS', ['Asia', 'Europe', 'UK', 'US', 'India']],
      ['PROCESSOR_PAYMENT_METHODS', ['Card', 'Netbanking', 'Wallets', 'Upi']],
      ['TRANSACTIONS_TYPE', ['Purchase', 'Refund', 'Dispute']],
      ['OVERVIEW_RISK_FRAUD', ['Week4', 'Week3', 'Week2', 'Week1']],
      ['CUSTOMER_BROWSERS_USED', ['Chrome', 'Firefox', 'Safari']],
    ])('gives %s fixed categories', (id, categories) => {
      expect(service.getxAxis(id, 'x').categories).toEqual(categories);
    });

    it('gives the dropoff chart six time slots and the semi donut its processors', () => {
      expect(service.getxAxis('CUSTOMER_DROPOFF_TIMES', 'x').categories.length).toBe(6);
      expect(service.getxAxis('PROCESSORS_SEMI_DONUT_CHART', 'x')).toEqual(['RealBoom', 'Razorpay', 'Paypal', 'Paytm', 'Stripe']);
    });

    it('formats the horizontal stacked axis labels in thousands', () => {
      const axis = service.getxAxis('TRANSACTIONS_H_STACKED_CHART', 'x');
      expect(axis.categories).toEqual(service.generateCategories());
      expect(axis.labels.formatter(2500)).toBe('2.5K');
    });

    it('has no axis for an unknown graph', () => {
      expect(service.getxAxis('UNKNOWN', 'x')).toBeUndefined();
    });
  });

  describe('getLabels', () => {
    it.each([
      ['MERCHANT_PIE_CHART', 4],
      ['OVERVIEW_PIE_CHART', 3],
      ['TRANSACTIONS_PAYMENT_METHOD', 3],
      ['OVERVIEW_POLAR_AREA_CHART', 5],
      ['CUSTOMER_DECLINES', 2],
      ['CUSTOMER_LOCATIONS', 6],
      ['PAYMENT_POLAR_AREA_CHART', 5],
      ['OVERVIEW_PAYMENTS', 3],
      ['CUSTOMER_DROPOFFS', 1],
      ['OVERVIEW_TRANSACTIONS', 3],
      ['PROCESSOR_RADIAL_BAR_CHART', 5],
      ['PAYMENTS_DONUT_CHART', 5],
      ['TRANSACTIONS_DONUT_CHART', 5],
      ['TRANSACTIONS_RETRIES_DONUT_CHART', 5],
    ])('gives %s %i labels', (id, count) => {
      expect(service.getLabels(id)?.length).toBe(count);
    });

    it('has no labels for an unknown graph', () => {
      expect(service.getLabels('UNKNOWN')).toBeUndefined();
    });
  });

  describe('getchartResponsive', () => {
    it.each(['DASHBOARD_REPORTS_DISTRIBUTION', 'DASHBOARD_REPORTS_ENGINE', 'DASHBOARD_CHANNEL_PERFORMANCE'])('gives %s ascending breakpoints', (id) => {
      const responsive: Array<{ breakpoint: number }> = service.getchartResponsive(id);
      expect(responsive.length).toBeGreaterThan(0);
      const points = responsive.map((r) => r.breakpoint);
      expect([...points].sort((a, b) => a - b)).toEqual(points);
    });

    it('has none for an unknown graph', () => {
      expect(service.getchartResponsive('UNKNOWN')).toBeUndefined();
    });
  });

  describe('colors', () => {
    it.each(['light_mode', 'theme1', 'theme2', 'theme3', 'theme4', 'theme5', 'theme6'])('gives the %s palette five hex colours', (theme) => {
      const colors: string[] = service.getChartColors(theme);
      expect(colors.length).toBe(5);
      colors.forEach((c) => expect(c).toMatch(/^#[0-9a-fA-F]{6}$/));
    });

    it('gives the dark palette ten shuffled colours and nothing for an unknown theme', () => {
      const colors: string[] = service.getChartColors('dark_mode');
      expect(colors.length).toBe(10);
      expect(new Set(colors).size).toBe(10);
      expect(service.getChartColors('unknown')).toBeUndefined();
    });

    it('shuffleColors keeps every colour', () => {
      expect(service.shuffleColors(['a', 'b', 'c']).sort()).toEqual(['a', 'b', 'c']);
    });

    it('generates the category lists', () => {
      expect(service.generateCategories()).toEqual(['PG', 'POS', 'IVR', 'POP']);
      expect(service.generateRoutingCategories()).toEqual(['Asia', 'Europe', 'UK', 'US', 'India']);
    });
  });
});
