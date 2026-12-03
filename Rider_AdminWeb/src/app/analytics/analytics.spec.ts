import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { PrivilegeStub } from '../../testing/component-test.helpers';
import { LOCATION_GEOCODE_URL } from '../shared/constants/service-urls.constants';
import { AdminMapService } from '../shared/map/admin-map.service';
import { ApiService } from '../shared/services/api-service';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { NotificationService } from '../shared/services/notification-service';
import { Analytics, DriverRow, RevenueTrend, RidesData, ZoneRow } from './analytics';
import { ANALYTICS_TABS, HEATMAP_DAY_KEYS } from './analytics.constants';

type Priv = Record<string, unknown>;

describe('Analytics screen logic', () => {
  const api = { get: vi.fn(), getBlob: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const mapService = { create: vi.fn() };
  const envelope = { get: vi.fn() };
  let c: Analytics;
  let fixture: ComponentFixture<Analytics>;
  let priv: Priv;

  const rides = (over: Partial<RidesData> = {}): RidesData => ({
    total_rides: 10, completed: 8, avg_fare: { code: 'INR', value: 120.5 }, cancelled_user_pct: 30, cancelled_driver_pct: 10,
    daily_rides: [{ date: 'd1', ride_count: 4 }, { date: 'd2', ride_count: 2 }],
    peak_hours: [{ day: 0, hour: 8, ride_count: 3 }, { day: 0, hour: 9, ride_count: 10 }, { day: 0, hour: 10, ride_count: 20 }, { day: 0, hour: 11, ride_count: 0 }], ...over,
  });

  beforeEach(async () => {
    [api.get, api.getBlob, notify.success, notify.error, mapService.create, envelope.get].forEach((m) => m.mockReset());
    api.get.mockImplementation((url: string) => {
      if (url.endsWith('/revenue')) return of({ summary: { gross_revenue: { code: 'INR', value: 1 }, net_revenue: { code: 'INR', value: 2 }, platform_commission: { code: 'INR', value: 3 }, gst_collected: { code: 'INR', value: 4 } }, trend: [{ period: 'Jan', gross_revenue: { code: 'INR', value: 100 }, net_revenue: { code: 'INR', value: 80 } }, { period: 'Feb', gross_revenue: { code: 'INR', value: 50 }, net_revenue: { code: 'INR', value: 40 } }] });
      if (url.endsWith('/summary')) return of({ zeta: 1, totalDrivers: 5, totalRides: 7, alpha_beta: 2, camelCase: 3 });
      return of({});
    });
    await TestBed.configureTestingModule({
      declarations: [Analytics],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: AdminMapService, useValue: mapService },
        { provide: EnvelopeHttpService, useValue: envelope },
      ],
    }).overrideComponent(Analytics, { set: { template: '', templateUrl: undefined, styleUrls: [] } }).compileComponents();
    fixture = TestBed.createComponent(Analytics);
    c = fixture.componentInstance;
    priv = c as unknown as Priv;
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.useRealTimers();
    document.getElementById('zones-map')?.remove();
  });

  it('initialises tab columns, cards and loads summary plus revenue', () => {
    c.ngOnInit();
    expect(api.get).toHaveBeenCalledWith('/admin/analytics/summary');
    expect(api.get).toHaveBeenCalledWith('/admin/analytics/revenue', { from_date: c.dateForm.value.from, to_date: c.dateForm.value.to });
    expect(c.tabs).toBe(ANALYTICS_TABS);
    expect(c.days).toBe(HEATMAP_DAY_KEYS);
    expect(c.hours).toHaveLength(24);
    expect(c.ridesStatCards).toHaveLength(3);
    expect(c.customersStatCards).toHaveLength(4);
    expect(c.revenueSummary.net_revenue).toEqual({ code: 'INR', value: 2 });
    expect(c.revenueTrend).toHaveLength(2);
    expect(c.revenueLoading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.maxGrossRevenue).toBe(100);
    expect(c.getRevenueBarHeight({ code: 'INR', value: 50 })).toBe(50);
    expect(c.getRevenueBarHeight(null)).toBe(0);
    expect(c.dateForm.value.from).toMatch(/^\d{4}-\d{2}-01$/);
  });

  it('orders and labels the platform summary, preferring known keys', () => {
    expect(c.platformSummaryItems).toEqual([]);
    c.ngOnInit();
    const items = c.platformSummaryItems;
    expect(items.map((i) => i.key)).toEqual(['totalRides', 'totalDrivers', 'alpha_beta', 'camelCase', 'zeta']);
    expect(items[0].label).toBe('adminAnalytics.summary.labels.totalRides');
    expect(items[2].label).toBe('Alpha Beta');
    expect(items[3].label).toBe('Camel Case');
    c.platformSummary = { activeVendors: 1, aaa: 2, totalRides: 3 };
    expect(c.platformSummaryItems.map((i) => i.key)).toEqual(['totalRides', 'activeVendors', 'aaa']);
    c.platformSummary = { aaa: 2, activeVendors: 1 };
    expect(c.platformSummaryItems.map((i) => i.key)).toEqual(['activeVendors', 'aaa']);
  });

  it('handles summary failure', () => {
    api.get.mockImplementation((url: string) => (url.endsWith('/summary') ? throwError(() => new Error('x')) : of({})));
    c.ngOnInit();
    expect(c.summaryError).toBe(true);
    expect(c.platformSummary).toBeNull();
  });

  it('keeps defaults for an empty revenue payload and resets on failure', () => {
    api.get.mockReturnValue(of({}));
    c.loadRevenue();
    expect(c.revenueSummary.gross_revenue).toBeNull();
    expect(c.revenueTrend).toEqual([]);
    expect(c.maxGrossRevenue).toBe(1);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadRevenue();
    expect(c.revenueError).toBe(true);
    expect(notify.error).toHaveBeenCalledWith('adminAnalytics.messages.revenueFailed');
    expect(c.revenueLoading).toBe(false);
  });

  it('loads rides, rebuilds the cards and draws the charts', () => {
    api.get.mockReturnValue(of(rides()));
    c.loadRides();
    expect(c.ridesData.total_rides).toBe(10);
    expect(c.ridesStatCards.map((s) => s.value)).toEqual(['10', '8', '₹120.50']);
    expect(c.maxDailyRides).toBe(4);
    expect(c.getDailyRideBarHeight(2)).toBe(50);
    expect(c.getPeakIntensityClass(0, 8)).toBe('intensity-low');
    expect(c.getPeakIntensityClass(0, 9)).toBe('intensity-mid');
    expect(c.getPeakIntensityClass(0, 10)).toBe('intensity-high');
    expect(c.getPeakIntensityClass(0, 11)).toBe('intensity-none');
    expect(c.getPeakIntensityClass(3, 3)).toBe('intensity-none');
    expect(c.getPeakTooltip('mon', 9, 0)).toBe('adminAnalytics.rides.peakTooltip');
    expect(c.cancelSegments.map((s) => s.value)).toEqual([30, 10]);
    expect(c.getCancelArcStyle(0)['stroke']).toBe('#ef4444');
    expect(c.getCancelArcStyle(0)['stroke-dasharray']).toBe('188.50 62.83');
    const second = c.getCancelArcStyle(1);
    expect(second['stroke']).toBe('#f97316');
    expect(second['stroke-dashoffset']).toBe('-188.50');
    api.get.mockReturnValue(of(null));
    c.loadRides();
    expect(c.ridesData.total_rides).toBe(10);
  });

  it('copes with missing ride details', () => {
    c.ridesData = { total_rides: 0, completed: 0, avg_fare: null, cancelled_user_pct: 0, cancelled_driver_pct: 0, daily_rides: [], peak_hours: undefined as unknown as [] };
    expect(c.maxDailyRides).toBe(1);
    expect(c.getPeakIntensityClass(0, 0)).toBe('intensity-none');
    expect(c.getCancelArcStyle(0)['stroke-dasharray']).toBe('0.00 251.33');
    c.ridesData.daily_rides = undefined as unknown as [];
    expect(c.maxDailyRides).toBe(1);
    c.ridesData.cancelled_user_pct = undefined as unknown as number;
    expect(c.cancelSegments[0].value).toBe(0);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadRides();
    expect(c.ridesError).toBe(true);
    expect(notify.error).toHaveBeenCalledWith('adminAnalytics.messages.ridesFailed');
    expect(c.ridesData.daily_rides).toEqual([]);
    expect(c.ridesLoading).toBe(false);
    expect(c.getPeakTooltip('tue', 1, 1)).toBe('adminAnalytics.rides.peakTooltip');
  });

  it('loads drivers and renders leaderboard cells', () => {
    const d1: DriverRow = { name: 'A', city: 'Hyd', total_rides: 5, total_requests: 10, avg_rating: 4.5, feedback_count: 2, acceptance_rate: 0.5 };
    const d2: DriverRow = { name: 'B', city: '', total_rides: 1000, total_requests: 0, avg_rating: 0, feedback_count: 0, acceptance_rate: 0 };
    const d3: DriverRow = { name: 'C', city: 'X', total_rides: 1, total_requests: 1, avg_rating: 3, feedback_count: 0, acceptance_rate: 1 };
    api.get.mockReturnValue(of({ data: [d1, d2, d3] }));
    c.ngOnInit();
    c.loadDrivers();
    const cell = (key: string, r: DriverRow) => c.driverColumns.find((x) => x.key === key)!.render!(r);
    expect(cell('rank', d2)).toBe('2');
    expect(cell('city', d1)).toBe('Hyd');
    expect(cell('city', d2)).toBe('adminShared.fields.none');
    expect(cell('total_rides', d1)).toContain('5 · ');
    expect(cell('total_rides', d2)).toBe('1,000');
    expect(cell('avg_rating', d1)).toContain('4.5 / 5 · ');
    expect(cell('avg_rating', d3)).toBe('3.0 / 5');
    expect(cell('avg_rating', d2)).toBe('adminShared.fields.none');
    expect(cell('acceptance_rate', d1)).toBe('50%');
    expect(cell('acceptance_rate', d2)).toBe('adminShared.fields.none');
    api.get.mockReturnValue(of({}));
    c.loadDrivers();
    expect(c.driverRows).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadDrivers();
    expect(c.driversError).toBe(true);
    expect(notify.error).toHaveBeenCalledWith('adminAnalytics.messages.driversFailed');
  });

  it('loads vendors and handles failure', () => {
    api.get.mockReturnValue(of({ data: [{ company_name: 'V', total_vehicles: 2, active_vehicles: 1, fleet_utilisation_pct: 50 }] }));
    c.loadVendors();
    expect(c.vendorRows).toHaveLength(1);
    api.get.mockReturnValue(of({}));
    c.loadVendors();
    expect(c.vendorRows).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadVendors();
    expect(c.vendorsError).toBe(true);
    expect(notify.error).toHaveBeenCalledWith('adminAnalytics.messages.vendorsFailed');
    expect(c.getVendorInitial('abc')).toBe('A');
    expect(c.getVendorInitial('')).toBe('?');
  });

  it('loads customers with and without a trend and renders trend cells', () => {
    c.ngOnInit();
    api.get.mockReturnValue(of({ dau: 10, mau: 100, retention_rate: 40, avg_ltv: { code: 'INR', value: 2500 }, trend: [{ period: 'Jun', returning: 5, new: 3 }] }));
    c.loadCustomers();
    expect(c.customersStatCards.map((s) => s.value)).toEqual(['10', '100', '40%', '₹2,500.00']);
    expect(c.customerTrendData).toEqual([{ period: 'Jun', returning: 5, new: 3 }]);
    expect(c.maxCustomerValue).toBe(8);
    expect(c.getCustomerBarHeight(4)).toBe(50);
    const cell = (key: string) => c.customerTrendColumns.find((x) => x.key === key)!.render!(c.customerTrendData[0]);
    expect(cell('returning')).toBe('5');
    expect(cell('new')).toBe('3');
    expect(cell('total')).toBe('8');
    api.get.mockReturnValue(of({ dau: 1, mau: 2, retention_rate: 3, avg_ltv: { code: 'INR', value: 4 }, trend: [] }));
    c.loadCustomers();
    expect(c.customerTrendData).toHaveLength(1);
    api.get.mockReturnValue(of(null));
    c.loadCustomers();
    expect(c.customersData.dau).toBe(1);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadCustomers();
    expect(c.customersError).toBe(true);
    expect(c.customerTrendData).toEqual([]);
    expect(c.maxCustomerValue).toBe(1);
    expect(notify.error).toHaveBeenCalledWith('adminAnalytics.messages.customersFailed');
  });

  it('renders revenue trend cells and zone cells', () => {
    c.ngOnInit();
    const rev = (key: string) => c.revenueTrendColumns.find((x) => x.key === key)!.render!({ period: 'p', gross_revenue: { code: 'INR', value: 1234 }, net_revenue: { code: 'INR', value: 99 } });
    expect(rev('gross_revenue')).toBe('₹1,234.00');
    expect(rev('net_revenue')).toBe('₹99.00');
    // A legacy bare number (rolling deploy) is still shown as money.
    const legacy = c.revenueTrendColumns.find((x) => x.key === 'gross_revenue')!.render!({ period: 'p', gross_revenue: 5 as unknown as RevenueTrend['gross_revenue'], net_revenue: null });
    expect(legacy).toBe('₹5.00');
    const zone = (key: string, z: ZoneRow) => c.zoneColumns.find((x) => x.key === key)!.render!(z);
    const z: ZoneRow = { zone_name: 'A', ride_count: 2000, intensity: 0.5, lat: 17.38, lng: 78.48 };
    expect(zone('ride_count', z)).toBe('2,000');
    expect(zone('intensity', z)).toBe('50%');
    expect(zone('latLng', z)).toBe('17.3800, 78.4800');
    expect(zone('latLng', { ...z, lat: undefined })).toBe('adminAnalytics.zones.resolving');
  });

  it('switches tabs, loading each and tearing down the map when leaving zones', () => {
    c.ngOnInit();
    const urls = () => api.get.mock.calls.map((x) => x[0]);
    for (const tab of ['rides', 'drivers', 'vendors', 'customers', 'unknown']) {
      api.get.mockClear();
      c.setActiveTab(tab);
      expect(c.activeTab).toBe(tab);
      if (tab !== 'unknown') expect(urls()).toEqual([`/admin/analytics/${tab}`]);
      else expect(api.get).not.toHaveBeenCalled();
    }
    const destroy = vi.fn();
    priv['zoneMap'] = { destroy };
    c.setActiveTab('zones');
    expect(destroy).not.toHaveBeenCalled();
    c.setActiveTab('revenue');
    expect(destroy).toHaveBeenCalled();
    expect(priv['zoneMap']).toBeNull();
  });

  it('validates the date range before reloading or exporting', () => {
    c.ngOnInit();
    api.get.mockClear();
    c.dateForm.patchValue({ from: '2026-02-10', to: '2026-02-01' });
    c.onDateChange();
    expect(notify.error).toHaveBeenCalledWith('adminAnalytics.messages.dateRangeInvalid');
    expect(api.get).not.toHaveBeenCalled();
    c.exportCSV();
    expect(notify.error).toHaveBeenCalledTimes(2);
    expect(api.getBlob).not.toHaveBeenCalled();
    c.dateForm.patchValue({ from: '2026-02-01', to: '2026-02-10' });
    c.onDateChange();
    expect(api.get).toHaveBeenCalledWith('/admin/analytics/revenue', { from_date: '2026-02-01', to_date: '2026-02-10' });
    api.get.mockClear();
    c.refreshActiveTab();
    expect(api.get).toHaveBeenCalledWith('/admin/analytics/summary');
    expect(api.get).toHaveBeenCalledWith('/admin/analytics/revenue', expect.anything());
  });

  it('exports csv, guards re-entry and reports failure', () => {
    c.ngOnInit();
    const create = vi.fn(() => 'blob:a');
    const revoke = vi.fn();
    window.URL.createObjectURL = create;
    window.URL.revokeObjectURL = revoke;
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    c.dateForm.patchValue({ from: '2026-02-01', to: '2026-02-10' });
    const gate = new Subject<Blob>();
    api.getBlob.mockReturnValue(gate);
    c.exportCSV();
    expect(c.exportLoading).toBe(true);
    c.exportCSV();
    expect(api.getBlob).toHaveBeenCalledTimes(1);
    expect(api.getBlob).toHaveBeenCalledWith('/admin/analytics/export', { tab: 'revenue', from_date: '2026-02-01', to_date: '2026-02-10' });
    gate.next(new Blob(['a']));
    gate.complete();
    expect(click).toHaveBeenCalled();
    expect(revoke).toHaveBeenCalledWith('blob:a');
    expect(notify.success).toHaveBeenCalledWith('adminAnalytics.messages.exportSuccess');
    expect(c.exportLoading).toBe(false);
    api.getBlob.mockReturnValue(throwError(() => new Error('x')));
    c.exportCSV();
    expect(notify.error).toHaveBeenLastCalledWith('adminAnalytics.messages.exportFailed');
    expect(c.exportLoading).toBe(false);
  });

  describe('zones and the map', () => {
    const zones = (): ZoneRow[] => [
      { zone_name: 'Hi', ride_count: 9, intensity: 0.9, lat: 17.4, lng: 78.4 },
      { zone_name: 'Mid', ride_count: 5, intensity: 0.5, lat: 17.5, lng: 78.5 },
      { zone_name: 'Lo', ride_count: 1, intensity: 0.1, lat: 17.6, lng: 78.6 },
    ];
    /** A fake map that records what the screen draws; the service hands it out as the created map. */
    const fakeMap = () => {
      const layer = { addMarker: vi.fn(() => ({ openTooltip: vi.fn() })), addPolygon: vi.fn(), addCircle: vi.fn(), clear: vi.fn() };
      const map = {
        provider: 'osm' as const,
        setView: vi.fn(),
        getZoom: vi.fn(() => 11),
        getBounds: vi.fn(),
        fitBounds: vi.fn(),
        createLayer: vi.fn(() => layer),
        onClick: vi.fn(),
        resize: vi.fn(),
        destroy: vi.fn(),
      };
      mapService.create.mockResolvedValue(map);
      return { map, layer };
    };
    const mount = () => {
      const el = document.createElement('div');
      el.id = 'zones-map';
      document.body.appendChild(el);
      return el;
    };
    const init = () => (priv['initZoneMap'] as () => void).call(c);
    const draw = () => (priv['drawZoneMap'] as () => Promise<void>).call(c);

    it('loads zones and schedules the map', () => {
      vi.useFakeTimers();
      const schedule = vi.spyOn(priv as unknown as { initZoneMap: () => void }, 'initZoneMap').mockImplementation(() => undefined);
      api.get.mockReturnValue(of({ data: zones() }));
      c.loadZones();
      expect(c.zoneRows).toHaveLength(3);
      expect(c.geocodingStatus).toBe('idle');
      vi.advanceTimersByTime(130);
      expect(schedule).toHaveBeenCalled();
      api.get.mockReturnValue(of({}));
      c.loadZones();
      expect(c.zoneRows).toEqual([]);
      api.get.mockReturnValue(throwError(() => new Error('x')));
      c.loadZones();
      expect(c.zonesError).toBe(true);
      expect(notify.error).toHaveBeenCalledWith('adminAnalytics.messages.zonesFailed');
    });

    it('does nothing without its container', () => {
      init();

      expect(mapService.create).not.toHaveBeenCalled();
      expect(priv['zoneMap']).toBeNull();
    });

    it('draws coloured zone circles and markers and fits the bounds', async () => {
      const { map, layer } = fakeMap();
      mount();
      c.zoneRows = zones();

      init();
      await vi.waitFor(() => expect(map.resize).toHaveBeenCalled());

      expect(mapService.create).toHaveBeenCalledWith(expect.any(HTMLElement), expect.objectContaining({ zoom: 11 }));
      expect(layer.addCircle).toHaveBeenCalledTimes(6);
      const colours = layer.addMarker.mock.calls.map((call) => (call as unknown as [unknown, { fillColor: string }])[1].fillColor);
      expect(colours).toEqual(['#ef4444', '#f59e0b', '#60a5fa']);
      expect(map.fitBounds).toHaveBeenCalledWith([[17.4, 78.4], [17.5, 78.5], [17.6, 78.6]], { padding: 60, maxZoom: 13 });
      // a second draw removes the previous shapes first
      await draw();
      expect(layer.clear).toHaveBeenCalledTimes(2);
    });

    it('labels each zone marker with its name, ride count and share', async () => {
      const { map, layer } = fakeMap();
      mount();
      c.zoneRows = [zones()[0]];

      init();
      await vi.waitFor(() => expect(map.resize).toHaveBeenCalled());

      expect(layer.addMarker).toHaveBeenCalledWith(
        [17.4, 78.4],
        expect.objectContaining({ radius: 6 + Math.round(0.9 * 9) }),
        { tooltip: 'adminAnalytics.zones.popup' },
      );
    });

    it('centres on a single zone', async () => {
      const { map } = fakeMap();
      mount();
      c.zoneRows = [zones()[0]];

      init();
      await vi.waitFor(() => expect(map.resize).toHaveBeenCalled());

      expect(map.setView).toHaveBeenLastCalledWith([17.4, 78.4], 13);
      expect(map.fitBounds).not.toHaveBeenCalled();
    });

    it('looks up zones without coordinates through the backend and tolerates failed lookups', async () => {
      const { map } = fakeMap();
      mount();
      envelope.get
        .mockReturnValueOnce(of([{ latitude: null, longitude: null }, { latitude: 17.1, longitude: 78.1 }]))
        .mockReturnValueOnce(of([]))
        .mockReturnValueOnce(throwError(() => new Error('forbidden')));
      c.zoneRows = [{ zone_name: 'A', ride_count: 1, intensity: 0.2 }, { zone_name: 'B', ride_count: 1, intensity: 0.2 }, { zone_name: 'C', ride_count: 1, intensity: 0.2 }];

      init();
      await vi.waitFor(() => expect(map.resize).toHaveBeenCalled());

      expect(envelope.get).toHaveBeenCalledTimes(3);
      expect(envelope.get).toHaveBeenCalledWith('workflow', LOCATION_GEOCODE_URL, { query: 'A, Hyderabad, India' });
      expect(c.geocodingStatus).toBe('done');
      expect(c.zoneRows[0].lat).toBe(17.1);
      expect(c.zoneRows[1].lat).toBeUndefined();
      expect(c.zoneRows[2].lat).toBeUndefined();
      expect(map.setView).toHaveBeenCalledWith([17.1, 78.1], 13);
    });

    it('stops quietly when no zone could be placed or the map is gone', async () => {
      const { map } = fakeMap();
      mount();
      envelope.get.mockReturnValue(of([]));
      c.zoneRows = [{ zone_name: 'A', ride_count: 1, intensity: 0.2 }];

      init();
      await vi.waitFor(() => expect(c.geocodingStatus).toBe('done'));
      expect(map.resize).not.toHaveBeenCalled();

      priv['zoneMap'] = null;
      await draw();
      priv['zoneMap'] = map;
      c.zoneRows = [];
      await draw();
      expect(map.resize).not.toHaveBeenCalled();
    });

    it('releases a map that arrives after the zones tab was left', async () => {
      const { map } = fakeMap();
      let arrive: (m: typeof map) => void = () => undefined;
      mapService.create.mockReturnValue(new Promise((resolve) => (arrive = resolve)));
      mount();
      c.zoneRows = zones();

      init();
      c.activeTab = 'zones';
      c.setActiveTab('revenue');
      arrive(map);
      await Promise.resolve();
      await Promise.resolve();

      expect(map.destroy).toHaveBeenCalledTimes(1);
      expect(priv['zoneMap']).toBeNull();
    });
  });
});

describe('Analytics template privileges', () => {
  it('shows the export button only with its privilege', async () => {
    const access = new PrivilegeStub(['ADMIN_ANALYTICS_EXPORT']);
    await TestBed.configureTestingModule({
      declarations: [Analytics],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: { get: () => of({}), getBlob: vi.fn() } },
        { provide: NotificationService, useValue: { success: vi.fn(), error: vi.fn() } },
        { provide: EnvelopeHttpService, useValue: { get: vi.fn() } },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(Analytics);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelectorAll('button.btn-export').length).toBe(2);
    access.grant([]);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(el.querySelectorAll('button.btn-export').length).toBe(1);
  });
});
