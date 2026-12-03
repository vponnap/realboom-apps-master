import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { CityView } from '../cities/cities.models';
import { ConfigCitiesService } from '../cities/cities.service';
import { ConfigServiceability } from './serviceability';
import { PricingEstimateView, ServiceabilityView } from './serviceability.models';
import { ServiceabilityService } from './serviceability.service';
import { SERVICEABILITY_PERMISSION, SERVICEABILITY_SCREEN_KEY } from './serviceability.constants';

const VIEW: ServiceabilityView = {
  serviceable: true,
  cityCode: 'HYD',
  cityName: 'Hyderabad',
  tier: 'METRO',
  serviceStatus: 'LIVE',
  timezone: 'Asia/Kolkata',
  settings: {
    'pricing.nightStart': { value: '22:00', source: 'GLOBAL' },
    'dispatch.searchRadiiKm': { value: [2, 4, 6], source: 'CITY' },
    'custom.key': { value: 1, source: 'SOMEWHERE' },
  },
};
const ESTIMATE = partial<PricingEstimateView>({
  total: { code: 'USD', value: 150 }, surgeMultiplier: 1.2, fareConfigCityCode: 'HYD', pickupZoneName: 'Airport', pickupZoneType: 'AIRPORT',
  zonePickupFee: { code: 'USD', value: 50 }, pickupAllowed: false, dropInsideArea: true, longPickupFeeMax: { code: 'USD', value: 30 },
});

describe('ConfigServiceability', () => {
  const service = { check: vi.fn(), estimate: vi.fn() };
  const cities = { list: vi.fn() };
  const errors = { messageFor: vi.fn((_e: unknown, key: string) => `msg:${key}`) };
  let access: PrivilegeStub;
  let fixture: ComponentFixture<ConfigServiceability>;
  let c: ConfigServiceability;

  const city = (over: Partial<CityView>): CityView => partial<CityView>({ code: 'HYD', name: 'Hyderabad', ...over });

  async function setup(privileges: string[]): Promise<void> {
    access = new PrivilegeStub(privileges);
    await TestBed.configureTestingModule({
      declarations: [ConfigServiceability],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ServiceabilityService, useValue: service },
        { provide: ConfigCitiesService, useValue: cities },
        { provide: ApiErrorService, useValue: errors },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(ConfigServiceability);
    c = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    service.check.mockReset().mockReturnValue(of(VIEW));
    service.estimate.mockReset().mockReturnValue(of(ESTIMATE));
    cities.list.mockReset().mockReturnValue(of([
      city({ boundary: [[1, 1], [1, 2], [2, 2]] }),
      city({ code: 'VJA', name: 'Vijayawada', centerLat: 16.5, centerLng: 80.6, serviceRadiusKm: 10 }),
      city({ code: 'NOA', name: 'No area' }),
    ]));
  });

  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  it('uses the fixed screen key and permission', () => {
    expect(SERVICEABILITY_SCREEN_KEY).toBe('config.serviceability');
    expect(SERVICEABILITY_PERMISSION).toBe('view_serviceability');
  });

  it('draws the cities with an area and fits the map to them', async () => {
    await setup(['CONFIG_SERVICEABILITY_READ']);
    expect(c.areas().map((a) => a.code)).toEqual(['HYD', 'VJA']);
    expect(c.mapFit()).toEqual([[1, 1], [1, 2], [2, 2], [16.5, 80.6]]);
    expect(c.shapes().map((s) => s.kind)).toEqual(['polygon', 'circle']);
  });

  it('checks a clicked point, shows the city and its settings, and estimates when allowed', async () => {
    await setup(['CONFIG_SERVICEABILITY_READ', 'PRICING_ESTIMATE']);
    c.onMapClick([17.12345678, 78.5]);
    expect(service.check).toHaveBeenCalledWith(17.123457, 78.5);
    expect(c.pointForm.getRawValue()).toEqual({ lat: 17.123457, lng: 78.5 });
    expect(c.result()).toEqual(VIEW);
    expect(service.estimate).toHaveBeenCalledWith(expect.objectContaining({ pickupLat: 17.123457, vehicleType: 'CAB_ECONOMY', cityCode: 'HYD' }));
    expect(c.settingRows().map((r) => r.key)).toEqual(['dispatch.searchRadiiKm', 'pricing.nightStart', 'custom.key']);
    expect(c.settingRows()[0]).toMatchObject({ value: '2 → 4 → 6 km', sourceLabel: 'adminConfigCities.source.CITY' });
    expect(c.settingRows()[2]).toMatchObject({ label: 'Key', sourceLabel: 'SOMEWHERE' });
    expect(c.shapes().filter((s) => s.kind === 'marker')).toHaveLength(1);
    fixture.detectChanges();
    expect(text()).toContain('adminServiceability.serviceable');
    expect(text()).toContain('adminServiceability.estimate.pickupRestricted');
    expect(text()).toContain('Airport');
    expect(text()).toContain('$150.00');
    expect(text()).toContain('$50.00');
    expect(text()).toContain('$0.00'); // a missing drop fee shows zero in the estimate currency

    // drop mode: a click sets the drop and re-estimates; clearing it estimates again
    c.setMode('drop');
    c.onMapClick([17.2, 78.6]);
    expect(c.drop()).toEqual([17.2, 78.6]);
    expect(service.estimate).toHaveBeenLastCalledWith(expect.objectContaining({ dropLat: 17.2, dropLng: 78.6 }));
    expect(c.shapes().filter((s) => s.kind === 'marker')).toHaveLength(2);
    c.clearDrop();
    expect(c.drop()).toBeNull();
    expect(service.estimate).toHaveBeenCalledTimes(3);
  });

  it('shows the estimate panel only with PRICING_ESTIMATE and never calls it without', async () => {
    await setup(['CONFIG_SERVICEABILITY_READ']);
    expect(c.canEstimate).toBe(false);
    expect(text()).not.toContain('adminServiceability.estimate.title');
    c.onMapClick([1, 1]);
    c.runEstimate();
    expect(service.estimate).not.toHaveBeenCalled();
    access.grant(['PRICING_ESTIMATE']);
    fixture.detectChanges();
    expect(text()).toContain('adminServiceability.estimate.title');
  });

  it('checks typed coordinates only when valid', async () => {
    await setup(['CONFIG_SERVICEABILITY_READ']);
    c.checkTyped();
    expect(service.check).not.toHaveBeenCalled();
    c.pointForm.setValue({ lat: 95, lng: 10 });
    c.checkTyped();
    expect(service.check).not.toHaveBeenCalled();
    c.pointForm.setValue({ lat: 12, lng: 77 });
    c.checkTyped();
    expect(service.check).toHaveBeenCalledWith(12, 77);
  });

  it('reports a failed check, a failed estimate and a point outside every city', async () => {
    await setup(['CONFIG_SERVICEABILITY_READ', 'PRICING_ESTIMATE']);
    service.check.mockReturnValue(throwError(() => new Error('x')));
    c.onMapClick([1, 1]);
    expect(c.checkError()).toBe('msg:adminServiceability.checkError');
    expect(c.result()).toBeNull();

    service.check.mockReturnValue(of({ ...VIEW, serviceable: false, cityCode: null, cityName: null, tier: null, serviceStatus: null, settings: null }));
    service.estimate.mockReturnValue(throwError(() => new Error('y')));
    c.onMapClick([1, 1]);
    expect(c.settingRows()).toEqual([]);
    expect(c.estimateError()).toBe('msg:adminServiceability.estimateError');
    expect(c.estimate()).toBeNull();
    fixture.detectChanges();
    expect(text()).toContain('adminServiceability.notServiceable');
    expect(text()).toContain('adminServiceability.noCity');

    // invalid trip inputs block the estimate
    service.estimate.mockClear();
    c.estimateForm.controls.distanceKm.setValue(-1);
    c.runEstimate();
    expect(service.estimate).not.toHaveBeenCalled();
  });

  it('ignores a stale check when a new point is picked', async () => {
    await setup(['CONFIG_SERVICEABILITY_READ']);
    const first = new Subject<ServiceabilityView>();
    service.check.mockReturnValueOnce(first);
    c.onMapClick([1, 1]);
    c.onMapClick([2, 2]);
    first.next({ ...VIEW, cityCode: 'OLD' });
    expect(c.result()?.cityCode).toBe('HYD');
  });

  it('works without the city outlines', async () => {
    cities.list.mockReturnValue(throwError(() => new Error('forbidden')));
    await setup(['CONFIG_SERVICEABILITY_READ']);
    expect(c.areas()).toEqual([]);
    cities.list.mockReturnValue(of(null));
  });

  it('labels codes with raw fallbacks', async () => {
    await setup([]);
    expect(c.tierLabel('METRO')).toBe('adminConfigCities.tiers.METRO');
    expect(c.tierLabel('MEGA')).toBe('MEGA');
    expect(c.tierLabel(null)).toBe('adminShared.fields.none');
    expect(c.statusLabel('PAUSED')).toBe('adminConfigCities.serviceStatuses.PAUSED');
    expect(c.statusLabel('X')).toBe('X');
    expect(c.statusLabel(undefined)).toBe('adminShared.fields.none');
    expect(c.statusTone('LIVE')).toBe('success');
    expect(c.sourceTone('CITY')).toBe('info');
    expect(c.zoneTypeLabel('AIRPORT')).toBe('adminFareEngine.zoneTypes.AIRPORT');
    expect(c.zoneTypeLabel('SPACEPORT')).toBe('SPACEPORT');
    expect(c.zoneTypeLabel(null)).toBe('');
    expect(c.flagLabel(true)).toBe('adminShared.fields.yes');
    expect(c.flagLabel(false)).toBe('adminShared.fields.no');
    expect(c.flagLabel(null)).toBe('adminShared.fields.none');
    expect(c.rateCardLabel(ESTIMATE)).toBe('HYD');
    expect(c.rateCardLabel({ ...ESTIMATE, fareConfigCityCode: null })).toBe('adminServiceability.estimate.orgDefault');
  });
});
