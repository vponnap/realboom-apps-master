import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { TrainDashboardService } from './dashboard.service';
import { buildChartGeometry, donutGradient, formatDelta, sharePercent } from './dashboard.utils';

describe('TrainDashboardService', () => {
  let service: TrainDashboardService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainDashboardService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('opens the summary envelope', () => {
    let metrics: number | undefined;
    service.summary().subscribe((s) => (metrics = s.metrics.bookingsToday));
    const req = http.expectOne(`${TRAIN_ADMIN_URL}/dashboard/summary`);
    expect(req.request.method).toBe('GET');
    req.flush({ success: true, responseObject: { metrics: { bookingsToday: 7 }, statusDistribution: [], recentActivity: [] } });
    expect(metrics).toBe(7);
  });

  it('sends the period to the chart endpoint', () => {
    service.chart('30d').subscribe();
    const req = http.expectOne((r) => r.url === `${TRAIN_ADMIN_URL}/dashboard/chart`);
    expect(req.request.params.get('period')).toBe('30d');
    req.flush({ success: true, responseObject: { bookingTrend: [] } });
  });

  it('turns success:false into an UnwrappedError', () => {
    let error: UnwrappedError | undefined;
    service.summary().subscribe({ error: (e: UnwrappedError) => (error = e) });
    http.expectOne(`${TRAIN_ADMIN_URL}/dashboard/summary`).flush({ success: false, message: 'nope', errorCode: 'X' });
    expect(error?.message).toBe('nope');
    expect(error?.errorCode).toBe('X');
  });

  it('maps a 500 to an error with its status', () => {
    let error: UnwrappedError | undefined;
    service.chart('7d').subscribe({ error: (e: UnwrappedError) => (error = e) });
    http.expectOne((r) => r.url.endsWith('/dashboard/chart')).flush({ message: 'boom' }, { status: 500, statusText: 'Server Error' });
    expect(error?.status).toBe(500);
  });
});

describe('dashboard utils', () => {
  it('builds a donut gradient from the slices and skips an empty one', () => {
    expect(donutGradient([])).toBe('');
    expect(donutGradient([{ name: 'Confirmed', value: 1 }, { name: 'Failed', value: 1 }])).toContain('conic-gradient(#2e9e6b 0% 50%, #d64545 50% 100%)');
  });

  it('formats deltas by direction', () => {
    expect(formatDelta(2.345)).toEqual({ direction: 'up', text: '2.3' });
    expect(formatDelta(-1)).toEqual({ direction: 'down', text: '1.0' });
    expect(formatDelta(undefined)).toEqual({ direction: 'flat', text: '0.0' });
  });

  it('computes shares and chart geometry', () => {
    expect(sharePercent(1, 4)).toBe(25);
    expect(sharePercent(1, 0)).toBe(0);
    const g = buildChartGeometry([0, 10]);
    expect(g.dots.length).toBe(2);
    expect(g.bars[1].height).toBeGreaterThan(g.bars[0].height);
    expect(buildChartGeometry([]).line).toBe('');
  });
});
