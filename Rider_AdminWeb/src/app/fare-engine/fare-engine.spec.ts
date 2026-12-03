import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule, RouTimezoneService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { PrivilegeStub } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { GeoZoneService } from '../shared/services/geo-zone.service';
import { AdminMapService } from '../shared/map/admin-map.service';
import { NotificationService } from '../shared/services/notification-service';
import { FARE_ENGINE_STAT_TILES, FARE_ENGINE_TABS, VEHICLE_TYPES } from './fare-engine.constants';
import { FareEngine, FareEngineTab, GeoZone } from './fare-engine';
import { ConfigCitiesService } from '../config-settings/cities/cities.service';
import { ConfigVehicleTypesService } from '../config-settings/vehicle-types/vehicle-types.service';
import { RateCardService } from './rate-card.service';

/** Area fields every zone body carries (a zone saved before they existed gets the backend defaults). */
const AREA_DEFAULTS = { zoneType: 'OTHER', pickupFee: { code: 'INR', value: 0 }, dropFee: { code: 'INR', value: 0 }, vehicleTypes: [], pickupAllowed: true, priority: 0, queueEnabled: false };

const ALL = [
  'ADMIN_FARE_CONFIG_CREATE', 'PRICING_GEO_ZONE_CREATE', 'PRICING_GEO_ZONE_UPDATE', 'PRICING_GEO_ZONE_DELETE',
  'ADMIN_SURGE_ZONE_OVERRIDE_CLEAR', 'ADMIN_SURGE_ZONE_OVERRIDE_SET',
];

const SQUARE: number[][] = [[1, 1], [1, 2], [2, 2], [2, 1]];
const SQUARE_JSON = JSON.stringify(SQUARE);

const zone = (id: string, over: Partial<GeoZone> = {}): GeoZone => ({
  id, name: `Zone ${id}`, polygon_coordinates: SQUARE, base_fare_override: null, per_km_override: null, is_active: true, ...over,
});

/** A fake map that records what the screen draws, and keeps the handlers so tests can fire map and polygon clicks. */
function installMap() {
  const polygonHandlers: (() => void)[] = [];
  let clickHandler: (point: readonly [number, number]) => void = () => undefined;
  const layer = {
    addMarker: vi.fn(() => ({ openTooltip: vi.fn() })),
    addPolygon: vi.fn((_points: unknown, _style: unknown, options?: { onClick?: () => void }) => {
      if (options?.onClick) polygonHandlers.push(options.onClick);
    }),
    addCircle: vi.fn(),
    clear: vi.fn(),
  };
  const map = {
    provider: 'osm' as const,
    setView: vi.fn(),
    getZoom: vi.fn(() => 11),
    getBounds: vi.fn(() => ({ north: 2.123456789, south: 1, east: 4, west: 3 })),
    fitBounds: vi.fn(),
    createLayer: vi.fn(() => layer),
    onClick: vi.fn((handler: (point: readonly [number, number]) => void) => {
      clickHandler = handler;
    }),
    resize: vi.fn(),
    destroy: vi.fn(),
  };
  return { map, layer, polygonHandlers, click: (lat: number, lng: number) => clickHandler([lat, lng]) };
}

describe('FareEngine', () => {
  const api = { get: vi.fn(), post: vi.fn(), delete: vi.fn() };
  const zones = { list: vi.fn(), create: vi.fn(), update: vi.fn(), delete: vi.fn() };
  const appDialog = { confirm: vi.fn(), form: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn(), warning: vi.fn() };
  const tz = { formatDateTime: vi.fn((iso: string) => `at ${iso}`) };
  const mapService = { create: vi.fn() };
  const cities = { list: vi.fn() };
  const rateCards = { list: vi.fn(), create: vi.fn(), activate: vi.fn() };
  const vehicleCatalogue = { list: vi.fn() };
  let access: PrivilegeStub;
  let fixture: ComponentFixture<FareEngine>;
  let c: FareEngine;

  const camelConfig = () => ({
    vehicleRates: { 'cab economy': { baseFare: { code: 'INR', value: 50 }, perKmRate: { code: 'INR', value: 12 }, perMinuteRate: { code: 'INR', value: 1 }, minimumFare: { code: 'INR', value: 80 } }, bike: { baseFare: 20 } },
    surgeSettings: { maxSurgeMultiplier: 4, triggerDriverCountBelow: 3, triggerRideRequestsAbove: 9 },
  });

  beforeEach(async () => {
    access = new PrivilegeStub(ALL);
    api.get.mockReset().mockImplementation((url: string) => {
      if (url === '/admin/fare/config') return of(camelConfig());
      if (url === '/admin/surge/history') return of({ items: [{ id: 'h1', zoneId: 'z1', surgeMultiplier: 2, driversOnline: 2, activeRideRequests: 5, recordedAt: '2030-01-01' }], total: 31 });
      if (url === '/admin/surge/zones') return of([{ zoneId: 'z1', multiplier: 2 }, { zone: 'z2', surge: 1.5 }, { zone: 'z3', surge: 1 }, { zone: '', surge: 3 }]);
      return of({});
    });
    api.post.mockReset().mockReturnValue(of({}));
    api.delete.mockReset().mockReturnValue(of({}));
    zones.list.mockReset().mockReturnValue(of([
      { id: 'z1', name: 'One', polygonCoordinates: SQUARE, baseFareOverride: { code: 'INR', value: 5 }, perKmOverride: 2, active: false, city: 'Hyd' },
      { id: 'z2', name: 'Two', polygon_coordinates: SQUARE, base_fare_override: 1, per_km_override: 3, is_active: true },
      { id: 'z3', name: 'Bare' },
    ]));
    zones.create.mockReset().mockReturnValue(of({}));
    zones.update.mockReset().mockReturnValue(of({}));
    zones.delete.mockReset().mockReturnValue(of(undefined));
    appDialog.confirm.mockReset().mockReturnValue(of(true));
    appDialog.form.mockReset().mockReturnValue(of({ name: 'New', base: '9' }));
    notify.success.mockClear();
    notify.error.mockClear();
    notify.warning.mockClear();
    mapService.create.mockReset().mockResolvedValue(installMap().map);
    cities.list.mockReset().mockReturnValue(of([{ code: 'HYD', name: 'Hyderabad', active: true }]));
    vehicleCatalogue.list.mockReset().mockReturnValue(throwError(() => new Error('no access')));
    rateCards.list.mockReset().mockReturnValue(of([]));
    rateCards.create.mockReset().mockReturnValue(of({}));
    rateCards.activate.mockReset().mockReturnValue(of({}));
    await TestBed.configureTestingModule({
      declarations: [FareEngine],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: GeoZoneService, useValue: zones },
        { provide: AppDialogService, useValue: appDialog },
        { provide: NotificationService, useValue: notify },
        { provide: RouTimezoneService, useValue: tz },
        { provide: RouPrivilegeAccessService, useValue: access },
        { provide: AdminMapService, useValue: mapService },
        { provide: ConfigCitiesService, useValue: cities },
        { provide: RateCardService, useValue: rateCards },
        { provide: ConfigVehicleTypesService, useValue: vehicleCatalogue },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(FareEngine);
    c = fixture.componentInstance;
  });

  afterEach(() => {
    vi.useRealTimers();
    fixture.destroy();
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('exposes constants for tabs, vehicles and stat tiles', () => {
    expect(FARE_ENGINE_TABS.map((t) => t.id)).toContain('Surge History');
    expect(VEHICLE_TYPES.map((v) => v.value)).toContain('BATTERY_CAB');
    expect(FARE_ENGINE_STAT_TILES).toHaveLength(4);
  });

  it('loads config in camelCase API form, applying vehicle defaults, and tracks unsaved edits', () => {
    fixture.detectChanges();
    const rates = c.draftConfig.vehicle_rates;
    expect(Object.keys(rates)).toEqual(VEHICLE_TYPES.map((v) => v.value));
    expect(rates['CAB_ECONOMY']).toEqual({ base_fare: 50, per_km_rate: 12, per_minute_rate: 1, minimum_fare: 80 });
    expect(rates['BIKE'].base_fare).toBe(20);
    expect(rates['AUTO'].base_fare).toBe(0);
    expect(c.draftConfig.surge_settings).toEqual({ max_surge: 4, k_factor: 1.5, activation_threshold: 3, inflection_point: 9 });
    expect(c.draftConfig.effective_from).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/);
    expect(c.isLoadingConfig).toBe(false);
    expect(c.hasConfigChanges).toBe(false);
    expect(c.hasChanges).toBe(false);
    expect(c.hasPendingChanges()).toBe(false);
    c.setRateField('BIKE', 'base_fare', '25');
    expect(c.hasConfigChanges).toBe(true);
    expect(c.hasPendingChanges()).toBe(true);
    expect(c.configuredVehicleCount).toBe(2);
    expect(c.averageBaseFare).toBe((50 + 25) / 2);
  });

  it('loads config in snake_case form and falls back to defaults when parts are missing', () => {
    api.get.mockImplementation((url: string) => (url === '/admin/fare/config'
      ? of({ vehicle_rates: { BIKE: { base_fare: 7, per_km_rate: 1, per_minute_rate: 1, minimum_fare: 1 } }, surge_settings: { max_surge: 2, k_factor: 1, activation_threshold: 1, inflection_point: 1 }, night_charges: { enabled: true, start_time: '20:00', end_time: '05:00', multiplier: 2 } })
      : of(url.includes('history') ? [] : [])));
    fixture.detectChanges();
    expect(c.draftConfig.vehicle_rates['BIKE'].base_fare).toBe(7);
    expect(c.draftConfig.surge_settings.max_surge).toBe(2);
    expect(c.draftConfig.night_charges.enabled).toBe(true);
    api.get.mockImplementation(() => of({}));
    c.loadFareConfig();
    expect(c.draftConfig.surge_settings.max_surge).toBe(2);
    expect(c.draftConfig.night_charges.enabled).toBe(true);
    expect(c.draftConfig.vehicle_rates['AUTO'].base_fare).toBe(0);
    api.get.mockImplementation(() => of({ surgeSettings: {} }));
    c.loadFareConfig();
    expect(c.draftConfig.surge_settings).toMatchObject({ max_surge: 3, activation_threshold: 0, inflection_point: 0 });
  });

  it('reports a config load failure', () => {
    api.get.mockImplementation((url: string) => (url === '/admin/fare/config' ? throwError(() => new Error('x')) : of([])));
    fixture.detectChanges();
    expect(notify.error).toHaveBeenCalledWith('fareEngine.messages.configLoadFailed');
    expect(c.isLoadingConfig).toBe(false);
  });

  it('maps geo zones from both naming styles and tolerates failure', () => {
    fixture.detectChanges();
    expect(c.geoZones.map((z) => z.id)).toEqual(['z1', 'z2', 'z3']);
    expect(c.geoZones[0]).toMatchObject({ base_fare_override: 5, per_km_override: 2, is_active: false, city: 'Hyd' });
    expect(c.geoZones[1]).toMatchObject({ base_fare_override: 1, is_active: true });
    expect(c.geoZones[2]).toMatchObject({ polygon_coordinates: [], base_fare_override: null, is_active: true });
    expect(c.activeGeoZonesCount).toBe(2);
    zones.list.mockReturnValue(of(null));
    c.loadGeoZones();
    expect(c.geoZones).toEqual([]);
    zones.list.mockReturnValue(throwError(() => new Error('x')));
    c.loadGeoZones();
    expect(c.isLoadingZones).toBe(false);
  });

  it('loads surge history in both response shapes and builds the rendered columns', () => {
    fixture.detectChanges();
    expect(c.surgeHistory[0]).toEqual({ id: 'h1', zone: 'z1', surge_multiplier: 2, ratio: 2.5, created_at: '2030-01-01' });
    expect(c.historyTotal).toBe(31);
    expect(c.historyTotalPages).toBe(3);
    api.get.mockReturnValue(of([{ id: 'h2', zone_id: 'q', created_at: 'c', drivers_online: 0, active_ride_requests: 4 }, { id: 'h3', ratio: 0.5, zone: 'w', surge_multiplier: 1.5, createdAt: 'd' }]));
    c.historyZoneFilter = 'zz';
    c.loadSurgeHistory();
    expect(api.get).toHaveBeenLastCalledWith('/admin/surge/history', { page: 1, pageSize: 15, zoneId: 'zz' });
    expect(c.surgeHistory.map((h) => h.ratio)).toEqual([4, 0.5]);
    expect(c.surgeHistory[0].surge_multiplier).toBe(1);
    expect(c.historyTotal).toBe(2);
    api.get.mockReturnValue(of({}));
    c.loadSurgeHistory();
    expect(c.surgeHistory).toEqual([]);
    expect(c.historyTotal).toBe(0);
    expect(c.historyTotalPages).toBe(1);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadSurgeHistory();
    expect(c.isLoadingHistory).toBe(false);
    const col = (key: string) => c.surgeHistoryColumns.find((x) => x.key === key)!.render!;
    expect(col('surge_multiplier')({ id: '', zone: '', surge_multiplier: 2, ratio: 1, created_at: '' })).toBe('x2.0');
    expect(col('ratio')({ id: '', zone: '', surge_multiplier: 1, ratio: 1.234, created_at: '' })).toBe('1.23');
    expect(col('ratio')({ id: '', zone: '', surge_multiplier: 1, ratio: undefined as unknown as number, created_at: '' })).toBe('0.00');
    expect(col('created_at')({ id: '', zone: '', surge_multiplier: 1, ratio: 1, created_at: 'iso' })).toBe('at iso');
    expect(col('created_at')({ id: '', zone: '', surge_multiplier: 1, ratio: 1, created_at: '' })).toBe('');
  });

  it('keeps only surging zones, highest first, capped at ten', () => {
    fixture.detectChanges();
    expect(c.liveSurgeEntries).toEqual([{ zone: 'z1', surge: 2 }, { zone: 'z2', surge: 1.5 }]);
    expect(c.liveSurgeColumns.find((x) => x.key === 'surge')!.render!({ zone: 'a', surge: 1.5 })).toBe('x1.5');
    expect(c.statCards.map((s) => s.value)).toEqual(['2 / 5', '₹35.00', 2, 2]);
    api.get.mockReturnValue(of(Array.from({ length: 12 }, (_, i) => ({ zone: `z${i}`, surge: 2 + i / 10 }))));
    c.loadLiveSurge();
    expect(c.liveSurgeEntries).toHaveLength(10);
    expect(c.liveSurgeEntries[0].surge).toBeCloseTo(3.1);
    api.get.mockReturnValue(of(null));
    c.loadLiveSurge();
    expect(c.liveSurgeEntries).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadLiveSurge();
    expect(c.liveSurgeEntries).toEqual([]);
  });

  it('switches tabs, loading data lazily and tearing the map down when leaving geo-zones', async () => {
    vi.useFakeTimers();
    const leaflet = installMap();
    mapService.create.mockResolvedValue(leaflet.map);
    fixture.detectChanges();
    c.surgeHistory = [];
    api.get.mockClear();
    c.setActiveTab('Surge History');
    expect(api.get).toHaveBeenCalledWith('/admin/surge/history', expect.anything());
    expect(api.get).toHaveBeenCalledWith('/admin/surge/zones');
    c.geoZones = [];
    zones.list.mockClear();
    c.setActiveTab('Geo-Zones');
    expect(zones.list).toHaveBeenCalled();
    redraw();
    await vi.advanceTimersByTimeAsync(300);
    expect(mapService.create).toHaveBeenCalledWith(expect.any(HTMLElement), expect.objectContaining({ zoom: 11 }));
    c.setActiveTab('Calculator');
    expect(leaflet.map.destroy).toHaveBeenCalled();
    expect(c.activeTab).toBe('Calculator' as FareEngineTab);
  });

  it('publishes the config and reloads, or reports the failure', () => {
    fixture.detectChanges();
    c.setEffectiveFrom('2030-05-05T10:00');
    c.publishConfig();
    const [url, payload] = api.post.mock.lastCall!;
    expect(url).toBe('/admin/fare/config');
    expect(payload.effectiveFrom).toBe(new Date('2030-05-05T10:00').toISOString());
    expect(payload.vehicleRates['CAB_ECONOMY']).toEqual({ baseFare: { code: 'INR', value: 50 }, perKmRate: 12, perMinuteRate: 1, minimumFare: { code: 'INR', value: 80 } });
    expect(payload.surgeSettings).toEqual({ maxSurgeMultiplier: 4, triggerDriverCountBelow: 3, triggerRideRequestsAbove: 9 });
    expect(notify.success).toHaveBeenCalledWith('fareEngine.messages.publishSuccess');
    expect(c.isSaving).toBe(false);
    c.setEffectiveFrom('');
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'bad' } })));
    c.publishConfig();
    expect(api.post.mock.lastCall![1].effectiveFrom).toBeUndefined();
    expect(notify.error).toHaveBeenCalledWith('bad');
    api.post.mockReturnValue(throwError(() => ({ error: { message: 'm' } })));
    c.publishConfig();
    expect(notify.error).toHaveBeenLastCalledWith('m');
    api.post.mockReturnValue(throwError(() => ({ message: 'plain' })));
    c.publishConfig();
    expect(notify.error).toHaveBeenLastCalledWith('plain');
    api.post.mockReturnValue(throwError(() => ({})));
    c.publishConfig();
    expect(notify.error).toHaveBeenLastCalledWith('fareEngine.messages.publishFailed');
    c.isSaving = true;
    api.post.mockClear();
    c.publishConfig();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('calculates a fare, deriving costs the API leaves out', () => {
    fixture.detectChanges();
    c.calcForm.patchValue({ distance_km: -1 });
    c.calculateFare();
    expect(api.post).not.toHaveBeenCalled();
    c.calcForm.patchValue({ distance_km: 10, ride_minutes: 20, vehicle_type: 'CAB_ECONOMY' });
    api.post.mockReturnValue(of({ baseFare: { code: 'INR', value: 50 }, surgeMultiplier: 1.5, totalFare: { code: 'INR', value: 300 } }));
    c.calculateFare();
    expect(api.post).toHaveBeenCalledWith('/admin/fare/calculate', expect.objectContaining({ vehicle_type: 'CAB_ECONOMY', distance_km: 10 }));
    expect(c.calcResult).toEqual({ base_fare: 50, distance_cost: 120, time_cost: 20, surge_multiplier: 1.5, night_multiplier: 1, total_fare: 300, geo_zone_override: null, currency: 'INR' });
    api.post.mockReturnValue(of({ base_fare: 1, distance_cost: 2, time_cost: 3, surge_multiplier: 4, night_multiplier: 5, total_fare: 6, geo_zone_override: { zone: 'z', base: 1, per_km: 2 } }));
    c.calculateFare();
    expect(c.calcResult).toMatchObject({ distance_cost: 2, night_multiplier: 5, geo_zone_override: { zone: 'z' } });
    api.post.mockReturnValue(of({}));
    c.calcForm.patchValue({ vehicle_type: 'NOPE' });
    c.calculateFare();
    expect(c.calcResult).toMatchObject({ base_fare: 0, distance_cost: 0, total_fare: 0 });
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'calc bad' } })));
    c.calculateFare();
    expect(notify.error).toHaveBeenCalledWith('calc bad');
    expect(c.isCalculating).toBe(false);
    c.isCalculating = true;
    api.post.mockClear();
    c.calculateFare();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('validates and creates a geo zone', () => {
    fixture.detectChanges();
    c.createGeoZone();
    expect(notify.warning).toHaveBeenCalledWith('fareEngine.geoZones.validation.nameRequired');
    c.newZoneName = ' North ';
    c.createGeoZone();
    expect(notify.warning).toHaveBeenLastCalledWith('fareEngine.geoZones.validation.minPointsRequired');
    expect(c.canCreateGeoZone).toBe(false);
    c.newZoneCoords = SQUARE_JSON;
    c.newZoneBase = '12';
    c.newZonePerKm = '3';
    expect(c.draftPointCount).toBe(4);
    expect(c.canCreateGeoZone).toBe(true);
    c.createGeoZone();
    expect(zones.create).toHaveBeenCalledWith({ name: 'North', polygonCoordinates: SQUARE, baseFareOverride: { code: 'INR', value: 12 }, perKmOverride: 3, active: true, city: '', ...AREA_DEFAULTS });
    expect(notify.success).toHaveBeenCalledWith('fareEngine.geoZones.messages.created');
    expect(c.newZoneName).toBe('');
    expect(c.newZoneCoords).toBe('');
    c.newZoneName = 'South';
    c.newZoneCoords = SQUARE_JSON;
    zones.create.mockReturnValue(throwError(() => new Error('x')));
    c.createGeoZone();
    expect(zones.create).toHaveBeenLastCalledWith(expect.objectContaining({ baseFareOverride: { code: 'INR', value: 0 }, perKmOverride: null }));
    expect(notify.error).toHaveBeenCalledWith('fareEngine.geoZones.messages.createFailed');
    expect(c.isCreatingZone).toBe(false);
  });

  it('writes the draft polygon into a selected zone', () => {
    fixture.detectChanges();
    c.saveDraftToSelectedZone();
    expect(notify.warning).toHaveBeenCalledWith('fareEngine.geoZones.messages.selectZonePrompt');
    c.selectedGeoZoneId = 'z1';
    c.saveDraftToSelectedZone();
    expect(notify.warning).toHaveBeenLastCalledWith('fareEngine.geoZones.validation.nameRequired');
    c.newZoneName = 'Renamed';
    c.newZoneCoords = SQUARE_JSON;
    c.newZoneBase = '4';
    c.saveDraftToSelectedZone();
    expect(zones.update).toHaveBeenCalledWith('z1', { name: 'Renamed', city: 'Hyd', polygonCoordinates: SQUARE, baseFareOverride: { code: 'INR', value: 4 }, perKmOverride: null, active: false, ...AREA_DEFAULTS });
    expect(notify.success).toHaveBeenCalledWith('fareEngine.geoZones.messages.polygonUpdated');
    expect(c.newZoneCoords).toBe('');
    c.selectedGeoZoneId = 'z3';
    c.newZoneName = 'B';
    c.newZoneCoords = SQUARE_JSON;
    zones.update.mockReturnValue(throwError(() => ({ error: { message: 'nope' } })));
    c.saveDraftToSelectedZone();
    expect(zones.update).toHaveBeenLastCalledWith('z3', expect.objectContaining({ city: '' }));
    expect(notify.error).toHaveBeenCalledWith('nope');
    c.isCreatingZone = true;
    zones.update.mockClear();
    c.saveDraftToSelectedZone();
    expect(zones.update).not.toHaveBeenCalled();
  });

  it('edits a zone through the form dialog without wiping its per-km override', () => {
    fixture.detectChanges();
    const z = c.geoZones[0];
    c.updateGeoZone(z);
    expect(zones.update).toHaveBeenCalledWith('z1', { name: 'New', city: 'Hyd', polygonCoordinates: SQUARE, baseFareOverride: { code: 'INR', value: 9 }, perKmOverride: 2, active: false, ...AREA_DEFAULTS });
    expect(notify.success).toHaveBeenCalledWith('fareEngine.geoZones.messages.updated');
    const cfg = appDialog.form.mock.calls[0][0] as { fields: { key: string; value: string }[] };
    expect(cfg.fields.map((f) => f.key)).toEqual(['name', 'base']);
    expect(cfg.fields[1].value).toBe('5');
    appDialog.form.mockReturnValue(of({ name: 'N', base: '' }));
    c.updateGeoZone(c.geoZones[2]);
    expect(zones.update).toHaveBeenLastCalledWith('z3', expect.objectContaining({ baseFareOverride: { code: 'INR', value: 0 }, perKmOverride: null, polygonCoordinates: [] }));
    zones.update.mockReturnValue(throwError(() => ({})));
    c.updateGeoZone(z);
    expect(notify.error).toHaveBeenCalledWith('fareEngine.geoZones.messages.updateFailed');
    zones.update.mockClear();
    appDialog.form.mockReturnValue(of(null));
    c.updateGeoZone(z);
    expect(zones.update).not.toHaveBeenCalled();
  });

  it('deletes a zone only when confirmed', () => {
    fixture.detectChanges();
    appDialog.confirm.mockReturnValue(of(false));
    c.deleteGeoZone(c.geoZones[0]);
    expect(zones.delete).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    c.deleteGeoZone(c.geoZones[0]);
    expect(zones.delete).toHaveBeenCalledWith('z1');
    expect(notify.success).toHaveBeenCalledWith('fareEngine.geoZones.messages.deleted');
    zones.delete.mockReturnValue(throwError(() => ({ message: 'locked' })));
    c.deleteGeoZone(c.geoZones[0]);
    expect(notify.error).toHaveBeenCalledWith('locked');
  });

  it('applies and removes a surge override', () => {
    fixture.detectChanges();
    c.applyOverride();
    expect(api.post).not.toHaveBeenCalled();
    c.setOverrideZone('z9');
    c.overrideForm.patchValue({ multiplier: 2, duration_mins: 30 });
    const before = Date.now();
    c.applyOverride();
    const [url, body] = api.post.mock.lastCall!;
    expect(url).toBe('/admin/surge/zones/z9/override');
    expect(body.multiplier).toBe(2);
    expect(new Date(body.expiresAt).getTime()).toBeGreaterThanOrEqual(before + 30 * 60000);
    expect(notify.success).toHaveBeenCalledWith('fareEngine.surgeHistory.messages.overrideApplied');
    expect(c.overrideForm.value.zone_id).toBe('');
    c.setOverrideZone('z9');
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'late' } })));
    c.applyOverride();
    expect(notify.error).toHaveBeenCalledWith('late');
    expect(c.isApplyingOverride).toBe(false);
    c.isApplyingOverride = true;
    api.post.mockClear();
    c.applyOverride();
    expect(api.post).not.toHaveBeenCalled();
    c.removeOverride('z9');
    expect(api.delete).toHaveBeenCalledWith('/admin/surge/zones/z9/override');
    expect(notify.success).toHaveBeenCalledWith('fareEngine.surgeHistory.messages.overrideRemoved');
    api.delete.mockReturnValue(throwError(() => new Error('x')));
    c.removeOverride('z9');
    expect(notify.error).toHaveBeenCalledWith('fareEngine.surgeHistory.messages.overrideRemoveFailed');
  });

  it('edits rates, surge settings and night charges immutably', () => {
    fixture.detectChanges();
    expect(c.getRateField('BIKE', 'base_fare')).toBe(20);
    expect(c.getRateField('UNKNOWN', 'base_fare')).toBe(0);
    c.draftConfig.vehicle_rates['BIKE'].minimum_fare = null;
    expect(c.getRateField('BIKE', 'minimum_fare')).toBe('');
    const before = c.draftConfig;
    c.setRateField('NEWTYPE', 'per_km_rate', '3.5');
    expect(c.draftConfig).not.toBe(before);
    expect(c.draftConfig.vehicle_rates['NEWTYPE']).toEqual({ base_fare: null, per_km_rate: 3.5, per_minute_rate: null, minimum_fare: null });
    c.setRateField('NEWTYPE', 'per_km_rate', 'abc');
    expect(c.draftConfig.vehicle_rates['NEWTYPE'].per_km_rate).toBe(0);
    c.setSurgeSetting('max_surge', '5');
    expect(c.draftConfig.surge_settings.max_surge).toBe(5);
    c.setSurgeSetting('max_surge', '');
    expect(c.draftConfig.surge_settings.max_surge).toBe(0);
    c.setNightCharge('enabled', true);
    c.setNightCharge('start_time', '21:00');
    expect(c.draftConfig.night_charges).toMatchObject({ enabled: true, start_time: '21:00' });
  });

  it('debounces the history filter and pages within bounds', () => {
    vi.useFakeTimers();
    fixture.detectChanges();
    api.get.mockClear();
    c.historyPage = 3;
    c.onHistoryFilterChange();
    c.onHistoryFilterChange();
    vi.advanceTimersByTime(399);
    expect(api.get).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1);
    expect(c.historyPage).toBe(1);
    expect(api.get).toHaveBeenCalledTimes(1);
    api.get.mockClear();
    c.onHistoryPage(0);
    c.onHistoryPage(99);
    c.onHistoryPage(1);
    expect(api.get).not.toHaveBeenCalled();
    c.onHistoryPage(2);
    expect(c.historyPage).toBe(2);
    expect(api.get).toHaveBeenCalledTimes(1);
    c.onHistoryFilterChange();
    fixture.destroy();
    api.get.mockClear();
    vi.advanceTimersByTime(1000);
    expect(api.get).not.toHaveBeenCalled();
  });

  it('manages the draft polygon points', () => {
    fixture.detectChanges();
    c.newZoneCoords = SQUARE_JSON;
    c.moveDraftPoint(0, -1);
    expect(c.draftCoordinates[0]).toEqual([1, 1]);
    c.moveDraftPoint(3, 1);
    expect(c.draftCoordinates[3]).toEqual([2, 1]);
    c.moveDraftPoint(0, 1);
    expect(c.draftCoordinates.slice(0, 2)).toEqual([[1, 2], [1, 1]]);
    c.removeDraftPoint(0);
    expect(c.draftPointCount).toBe(3);
    c.newZoneCoords = 'not json';
    expect(c.draftCoordinates).toEqual([]);
    c.newZoneCoords = '{"a":1}';
    expect(c.draftCoordinates).toEqual([]);
    c.newZoneCoords = JSON.stringify([[1, 2], ['x', 1], [3], [4, 5]]);
    expect(c.draftCoordinates).toEqual([[1, 2], [4, 5]]);
    c.refreshDraftMap();
    c.clearNewZoneCoords();
    expect(c.newZoneCoords).toBe('');
  });

  it('guards unsaved polygon work with confirmations and the beforeunload prompt', () => {
    fixture.detectChanges();
    const ev = { preventDefault: vi.fn(), returnValue: 'x' } as unknown as BeforeUnloadEvent;
    c.beforeUnload(ev);
    expect(ev.preventDefault).not.toHaveBeenCalled();
    let result: boolean | undefined;
    c.confirmDiscardChanges().subscribe((v) => (result = v));
    expect(result).toBe(true);
    expect(appDialog.confirm).not.toHaveBeenCalled();
    c.discardDraftPolygon();
    expect(appDialog.confirm).not.toHaveBeenCalled();
    c.newZoneCoords = SQUARE_JSON;
    expect(c.hasZoneDraftChanges).toBe(true);
    c.beforeUnload(ev);
    expect(ev.preventDefault).toHaveBeenCalled();
    expect(ev.returnValue).toBe('');
    appDialog.confirm.mockReturnValue(of(false));
    c.discardDraftPolygon();
    expect(c.newZoneCoords).toBe(SQUARE_JSON);
    c.confirmDiscardChanges().subscribe((v) => (result = v));
    expect(result).toBe(false);
    appDialog.confirm.mockReturnValue(of(true));
    c.discardDraftPolygon();
    expect(c.newZoneCoords).toBe('');
  });

  it('drives the map: draws zones, takes clicks, fits, and edits polygons', async () => {
    vi.useFakeTimers();
    const leaflet = installMap();
    mapService.create.mockResolvedValue(leaflet.map);
    fixture.detectChanges();
    c.setActiveTab('Geo-Zones');
    redraw();
    await vi.advanceTimersByTimeAsync(300);
    expect(leaflet.layer.addPolygon).toHaveBeenCalled();
    expect(leaflet.map.fitBounds).toHaveBeenCalledTimes(1);
    // click on the map appends a numbered draft point
    leaflet.click(5.1234567, 6.5);
    expect(c.draftCoordinates).toEqual([[5.123457, 6.5]]);
    leaflet.click(1, 1);
    leaflet.click(2, 2);
    expect(c.draftPointCount).toBe(3);
    // clicking a polygon selects its zone
    leaflet.polygonHandlers.forEach((cb) => cb());
    expect(c.selectedGeoZoneId).not.toBe('');
    // fit, current view and re-opening the map
    c.fitGeoZones();
    expect(leaflet.map.fitBounds).toHaveBeenCalledTimes(2);
    c.useCurrentMapView();
    expect(c.draftCoordinates).toEqual([[2.123457, 3], [2.123457, 4], [1, 4], [1, 3]]);
    c.setActiveTab('Geo-Zones');
    await vi.advanceTimersByTimeAsync(300);
    expect(leaflet.map.resize).toHaveBeenCalled();
    // editing a zone polygon is not an unsaved change until it is touched
    c.editZonePolygon(c.geoZones[1]);
    expect(c.newZoneName).toBe('Two');
    expect(c.newZoneBase).toBe('1');
    expect(c.newZonePerKm).toBe('3');
    expect(c.hasZoneDraftChanges).toBe(false);
    c.removeDraftPoint(0);
    expect(c.hasZoneDraftChanges).toBe(true);
    c.editZonePolygon(c.geoZones[2]);
    expect(c.newZoneBase).toBe('');
    expect(c.newZoneCoords).toBe('');
    c.selectGeoZone(c.geoZones[0]);
    expect(c.selectedGeoZoneId).toBe('z1');
    expect(c.overrideForm.value.zone_id).toBe('z1');
    c.selectGeoZone({ ...zone(''), name: 'NoId' });
    expect(c.overrideForm.value.zone_id).toBe('NoId');
    // after a click only while the geo-zones tab is active
    c.activeTab = 'Calculator';
    const count = c.draftPointCount;
    leaflet.click(9, 9);
    expect(c.draftPointCount).toBe(count);
  });

  it('does nothing map-related when the map or the container is missing', () => {
    vi.useFakeTimers();
    fixture.detectChanges();
    c.setActiveTab('Geo-Zones');
    vi.advanceTimersByTime(300);
    c.fitGeoZones();
    c.useCurrentMapView();
    c.refreshDraftMap();
    c.editZonePolygon(zone('x'));
    expect(c.newZoneName).toBe('Zone x');
    c.activeTab = 'Calculator';
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    c.setActiveTab('Geo-Zones');
    c.activeTab = 'Calculator';
    redraw();
    vi.advanceTimersByTime(300);
    expect(mapService.create).not.toHaveBeenCalled();
  });

  it('shows each action only with its privilege', () => {
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const text = () => el.textContent ?? '';
    const buttons = () => el.querySelectorAll('button').length;
    const withAll = buttons();
    access.grant([]);
    redraw();
    const publishRemoved = buttons();
    expect(publishRemoved).toBeLessThan(withAll);
    access.grant(['ADMIN_FARE_CONFIG_CREATE']);
    redraw();
    expect(buttons()).toBeGreaterThan(publishRemoved);
    expect(text()).toContain('fareEngine');
  });
  describe('city rate cards, zone area fields and zone surge', () => {
    const cityCard = (id: string, active: boolean) => ({
      id, active, effectiveFrom: '2026-10-01T00:00:00Z', createdBy: 'ops', cityCode: 'HYD',
      vehicleRates: { BIKE: { baseFare: { code: 'AED', value: 21 }, perKmRate: 6, perMinuteRate: 1, minimumFare: { code: 'AED', value: 40 } } },
      surgeSettings: { maxSurgeMultiplier: 2, triggerDriverCountBelow: 4, triggerRideRequestsAbove: 8 },
    });

    it('loads the cities and labels them', () => {
      fixture.detectChanges();
      expect(c.cities.map((x) => x.code)).toEqual(['HYD']);
      expect(c.cityLabel('HYD')).toBe('Hyderabad · HYD');
      expect(c.cityLabel('XYZ')).toBe('XYZ');
      expect(c.cityLabel('')).toBe('adminFareEngine.rateCard.orgDefault');
      cities.list.mockReturnValue(throwError(() => new Error('x')));
      (c as unknown as { loadCities(): void }).loadCities();
      expect(c.cities).toEqual([]);
    });

    it('switches to a city card, loads its active card and publishes and activates through Pricing', () => {
      fixture.detectChanges();
      rateCards.list.mockReturnValue(of([cityCard('new', true), cityCard('old', false)]));
      c.onRateCardCityChange('HYD');
      expect(rateCards.list).toHaveBeenCalledWith('HYD');
      expect(c.cityCards.map((x) => x.id)).toEqual(['new', 'old']);
      expect(c.cardDate(c.cityCards[0])).toBe('at 2026-10-01T00:00:00Z');
      expect(c.cardDate({ ...c.cityCards[0], effectiveFrom: null })).toBe('adminShared.fields.none');
      expect(c.cityCardMissing).toBe(false);
      expect(c.draftConfig.vehicle_rates['BIKE'].base_fare).toBe(21);
      expect(c.draftConfig.surge_settings.max_surge).toBe(2);
      expect(c.hasConfigChanges).toBe(false);
      c.onRateCardCityChange('HYD');
      expect(rateCards.list).toHaveBeenCalledTimes(1);

      c.publishConfig();
      expect(rateCards.create).toHaveBeenCalledWith(expect.objectContaining({ cityCode: 'HYD', active: true }));
      expect(c.rateCurrency).toBe('AED');
      expect(rateCards.create.mock.lastCall![0].vehicleRates.BIKE).toEqual({ baseFare: { code: 'AED', value: 21 }, perKmRate: 6, perMinuteRate: 1, minimumFare: { code: 'AED', value: 40 } });
      expect(notify.success).toHaveBeenCalledWith('adminFareEngine.rateCard.published');
      expect(api.post).not.toHaveBeenCalledWith('/admin/fare/config', expect.anything());

      rateCards.create.mockReturnValue(throwError(() => ({ message: 'dup' })));
      c.publishConfig();
      expect(notify.error).toHaveBeenCalledWith('dup');
      expect(c.isSaving).toBe(false);

      c.activateRateCard(c.cityCards[1]);
      expect(rateCards.activate).toHaveBeenCalledWith('old');
      expect(notify.success).toHaveBeenCalledWith('adminFareEngine.rateCard.activated');
      expect(c.activatingCardId).toBeNull();
      rateCards.activate.mockReturnValue(throwError(() => ({})));
      c.activateRateCard(c.cityCards[1]);
      expect(notify.error).toHaveBeenCalledWith('adminFareEngine.rateCard.activateFailed');
      c.activatingCardId = 'busy';
      rateCards.activate.mockClear();
      c.activateRateCard(c.cityCards[1]);
      expect(rateCards.activate).not.toHaveBeenCalled();
    });

    it('flags a city without a card, reports a failed load and confirms before dropping edits', () => {
      fixture.detectChanges();
      c.onRateCardCityChange('HYD');
      expect(c.cityCardMissing).toBe(true);
      redraw();
      expect((fixture.nativeElement as HTMLElement).textContent).toContain('adminFareEngine.rateCard.missing');

      rateCards.list.mockReturnValue(throwError(() => ({})));
      c.onRateCardCityChange('');
      c.onRateCardCityChange('HYD');
      expect(notify.error).toHaveBeenCalledWith('adminFareEngine.rateCard.loadFailed');

      c.setRateField('BIKE', 'base_fare', '99');
      appDialog.confirm.mockReturnValue(of(false));
      c.onRateCardCityChange('');
      expect(c.rateCardCity).toBe('HYD');
      appDialog.confirm.mockReturnValue(of(true));
      c.onRateCardCityChange('');
      expect(c.rateCardCity).toBe('');
      expect(api.get).toHaveBeenLastCalledWith('/admin/fare/config');
    });

    it('drops a late answer for a city that is no longer selected', () => {
      fixture.detectChanges();
      const late = new Subject<ReturnType<typeof cityCard>[]>();
      rateCards.list.mockReturnValueOnce(late);
      c.onRateCardCityChange('HYD');
      c.rateCardCity = 'BLR';
      late.next([cityCard('x', true)]);
      expect(c.cityCards).toEqual([]);
    });

    it('creates zones with their city, type, fees, vehicle types and rules', () => {
      fixture.detectChanges();
      c.newZoneName = 'Airport';
      c.newZoneCoords = SQUARE_JSON;
      c.newZoneDraft = { ...c.newZoneDraft, city: 'HYD', zoneType: 'AIRPORT', pickupFee: 50, dropFee: '20', priority: '5', pickupAllowed: false, queueEnabled: true };
      c.toggleZoneVehicle('BIKE', true);
      c.toggleZoneVehicle('AUTO', true);
      c.toggleZoneVehicle('AUTO', false);
      c.createGeoZone();
      expect(zones.create).toHaveBeenCalledWith(expect.objectContaining({
        city: 'HYD', zoneType: 'AIRPORT', pickupFee: { code: 'INR', value: 50 }, dropFee: { code: 'INR', value: 20 }, vehicleTypes: ['BIKE'], pickupAllowed: false, priority: 5, queueEnabled: true,
      }));
      expect(c.newZoneDraft.zoneType).toBe('OTHER');

      c.newZoneName = 'Bad';
      c.newZoneCoords = SQUARE_JSON;
      c.newZoneDraft = { ...c.newZoneDraft, pickupFee: -5 };
      expect(c.zoneValidationMessage).toBe('adminFareEngine.zone.errors.fee');
      expect(c.canCreateGeoZone).toBe(false);
    });

    it('saves the form fields into a zone only after they were loaded from it, keeping them otherwise', () => {
      zones.list.mockReturnValue(of([{ id: 'z1', name: 'Air', polygonCoordinates: SQUARE, active: true, city: 'HYD', zoneType: 'AIRPORT', pickupFee: { code: 'AED', value: 40 }, vehicleTypes: 'BIKE,AUTO' }]));
      fixture.detectChanges();
      const z = c.geoZones[0];
      expect(c.areaFieldsOf(z)).toMatchObject({ zone_type: 'AIRPORT', pickup_fee: 40, currency: 'AED', vehicle_types: ['BIKE', 'AUTO'] });
      expect(c.zoneTypeLabel(z.zone_type)).toBe('adminFareEngine.zoneTypes.AIRPORT');
      expect(c.zoneTypeLabel('MOON')).toBe('MOON');
      expect(c.zoneTypeLabel(undefined)).toBe('');

      // selected but not loaded: the zone keeps its own fields
      c.selectedGeoZoneId = 'z1';
      c.newZoneName = 'Air';
      c.newZoneCoords = SQUARE_JSON;
      c.saveDraftToSelectedZone();
      expect(zones.update).toHaveBeenLastCalledWith('z1', expect.objectContaining({ zoneType: 'AIRPORT', pickupFee: { code: 'AED', value: 40 }, vehicleTypes: ['BIKE', 'AUTO'] })); // saved in the zone's own currency

      // loaded through "edit polygon": the edited fields are saved
      c.editZonePolygon(c.geoZones[0]);
      expect(c.newZoneDraft).toMatchObject({ city: 'HYD', zoneType: 'AIRPORT', pickupFee: '40' });
      c.newZoneDraft = { ...c.newZoneDraft, zoneType: 'MALL' };
      c.saveDraftToSelectedZone();
      expect(zones.update).toHaveBeenLastCalledWith('z1', expect.objectContaining({ zoneType: 'MALL', city: 'HYD' }));
    });

    it('shows and clears a zone surge, and names zones in the live list', () => {
      zones.list.mockReturnValue(of([
        { id: 'z1', name: 'Air', polygonCoordinates: SQUARE, active: true, surgeMultiplier: 1.8, surgeExpiresAt: '2999-01-01T00:00:00Z' },
        { id: 'z2', name: 'Mall', polygonCoordinates: SQUARE, active: true },
      ]));
      fixture.detectChanges();
      expect(c.zoneSurgeActive(c.geoZones[0])).toBe(true);
      expect(c.zoneSurgeActive(c.geoZones[1])).toBe(false);
      expect(c.surgeUntil(c.geoZones[0])).toBe('at 2999-01-01T00:00:00Z');
      expect(c.surgeUntil(c.geoZones[1])).toBe('');
      redraw();
      expect(c.zoneName('z1')).toBe('Air');
      expect(c.zoneName('gone')).toBe('gone');
      expect(c.liveSurgeColumns.find((x) => x.key === 'zone')!.render!({ zone: 'z2', surge: 2 })).toBe('Mall');
      zones.list.mockClear();
      c.clearZoneSurge(c.geoZones[0]);
      expect(api.delete).toHaveBeenCalledWith('/admin/surge/zones/z1/override');
      expect(zones.list).toHaveBeenCalled();
    });

    it('shows the city publish and activate actions only with the Pricing privileges', () => {
      access.grant([]);
      fixture.detectChanges();
      rateCards.list.mockReturnValue(of([cityCard('new', true), cityCard('old', false)]));
      c.onRateCardCityChange('HYD');
      redraw();
      const el = fixture.nativeElement as HTMLElement;
      expect(el.textContent).not.toContain('fareEngine.publishConfig');
      expect(el.textContent).not.toContain('adminFareEngine.rateCard.activate');
      access.grant(['PRICING_FARE_CONFIG_CREATE', 'PRICING_FARE_CONFIG_ACTIVATE']);
      redraw();
      expect(el.textContent).toContain('fareEngine.publishConfig');
      expect(el.textContent).toContain('adminFareEngine.rateCard.activate');
    });
  });
  describe('vehicle types from Config settings', () => {
    const view = (code: string, name: string, sortOrder: number, extra: Record<string, unknown> = {}) => ({ code, name, sortOrder, ...extra }) as never;

    it('keeps the built-in types when the catalogue cannot be read', () => {
      fixture.detectChanges();
      expect(c.vehicleTypes.map((v) => v.value)).toEqual(['BIKE', 'AUTO', 'CAB_ECONOMY', 'CAB_PREMIUM', 'BATTERY_CAB']);
    });

    it('offers the onboarded types, a built-in one translated and the rest under their configured name', () => {
      vehicleCatalogue.list.mockReturnValue(of([view('SUV_XL', 'Family SUV', 5), view('BIKE', 'Bike', 1)]));
      fixture.detectChanges();
      expect(vehicleCatalogue.list).toHaveBeenCalledWith(undefined, false);
      expect(c.vehicleTypes.map((v) => v.value)).toEqual(['BIKE', 'SUV_XL']);
      expect(c.vehicleLabel(c.vehicleTypes[1])).toBe('Family SUV');
      expect(c.vehicleLabel(c.vehicleTypes[0])).toBe('fleet.vehicleTypes.bike');
      expect(c.draftConfig.vehicle_rates['SUV_XL']).toBeDefined();
      expect(c.calcForm.value.vehicle_type).toBe('BIKE');
    });

    it('asks for the configured types with their state in the city when another rate-card city is picked', () => {
      fixture.detectChanges();
      vehicleCatalogue.list.mockClear().mockReturnValue(of([view('AUTO', 'Auto', 1, { availableInCity: false, active: true })]));
      c.onRateCardCityChange('HYD');
      expect(vehicleCatalogue.list).toHaveBeenCalledWith('HYD', false);
      expect(c.vehicleTypes).toEqual([{ value: 'AUTO', labelKey: 'fleet.vehicleTypes.auto', offered: false }]);
    });

    it('lists the types that are switched off too and marks them, so their rates can be prepared before they go live', () => {
      vehicleCatalogue.list.mockReturnValue(of([
        view('BIKE', 'Bike', 1, { active: true }),
        view('SCOOTY', 'Scooty', 2, { active: false }),
        view('CAB_XL', 'Cab XL', 3, { active: false }),
      ]));
      fixture.detectChanges();
      fixture.detectChanges();

      expect(c.vehicleTypes.map((v) => [v.value, v.offered])).toEqual([['BIKE', true], ['SCOOTY', false], ['CAB_XL', false]]);
      expect(Object.keys(c.draftConfig.vehicle_rates)).toEqual(expect.arrayContaining(['BIKE', 'SCOOTY', 'CAB_XL']));
      expect((fixture.nativeElement as HTMLElement).querySelectorAll('[data-testid="vehicle-off"]')).toHaveLength(2);
    });

    it('does not mark the built-in types shown while the catalogue cannot be read', () => {
      fixture.detectChanges();
      fixture.detectChanges();

      expect(c.vehicleTypes.every((v) => v.offered === undefined)).toBe(true);
      expect((fixture.nativeElement as HTMLElement).querySelectorAll('[data-testid="vehicle-off"]')).toHaveLength(0);
    });

    it('stays clean when the catalogue arrives after the page loaded and adds a row for each type', () => {
      const types$ = new Subject<never[]>();
      vehicleCatalogue.list.mockReturnValue(types$);
      fixture.detectChanges();
      expect(c.hasConfigChanges).toBe(false);

      types$.next([view('BIKE', 'Bike', 1), view('SCOOTY', 'Scooty', 2), view('SUV_XL', 'Family SUV', 3)]);

      expect(c.vehicleTypes.map((v) => v.value)).toEqual(['BIKE', 'SCOOTY', 'SUV_XL']);
      expect(c.draftConfig.vehicle_rates['SCOOTY']).toBeDefined();
      expect(c.hasConfigChanges).toBe(false);
    });

    it('still shows unsaved changes after a real edit', () => {
      vehicleCatalogue.list.mockReturnValue(of([view('BIKE', 'Bike', 1), view('SCOOTY', 'Scooty', 2)]));
      fixture.detectChanges();

      c.setRateField('SCOOTY', 'base_fare', '15');

      expect(c.hasConfigChanges).toBe(true);
    });

    it('offers Publish only when there is a real edit and a rate to publish', () => {
      fixture.detectChanges();
      expect(c.canPublish).toBe(false);

      c.setRateField('BIKE', 'base_fare', '99');
      expect(c.canPublish).toBe(true);

      c.isSaving = true;
      expect(c.canPublish).toBe(false);
    });

    it('does not offer Publish for an edit that leaves every rate at zero', () => {
      fixture.detectChanges();
      c.draftConfig = { ...c.draftConfig, vehicle_rates: {} };
      c.cityCardMissing = true;

      expect(c.canPublish).toBe(false);
    });

    it('does not drop a saved rate whose type is no longer on offer', () => {
      vehicleCatalogue.list.mockReturnValue(of([view('AUTO', 'Auto', 1)]));
      fixture.detectChanges();
      expect(c.draftConfig.vehicle_rates['BIKE']).toMatchObject({ base_fare: 20 });
    });
  });
});
