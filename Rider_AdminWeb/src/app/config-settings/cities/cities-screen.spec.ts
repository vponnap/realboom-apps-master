import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { ConfigCities } from './cities';
import { CityView } from './cities.models';
import { ConfigCitiesService } from './cities.service';

const city = (code: string, over: Partial<CityView> = {}): CityView =>
  partial<CityView>({ code, name: `City ${code}`, timezone: 'Asia/Kolkata', active: true, updatedBy: null, updatedAt: '2026-10-01T10:00:00Z', ...over });

/** Service-area part of a body for a city without any area set. */
const EMPTY_AREA = { tier: null, serviceStatus: 'LIVE', centerLat: null, centerLng: null, serviceRadiusKm: null, boundary: [], locationId: null };

describe('ConfigCities screen', () => {
  const service = { list: vi.fn(), create: vi.fn(), update: vi.fn(), activate: vi.fn(), deactivate: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn(), fieldErrorsFor: vi.fn((): { field: string; message: string }[] => []) };
  const notifier = { success: vi.fn() };
  let access: PrivilegeStub;

  beforeEach(async () => {
    vi.useFakeTimers();
    access = new PrivilegeStub(['CONFIG_CITY_CREATE', 'CONFIG_CITY_UPDATE', 'CONFIG_CITY_DEACTIVATE_UPDATE']);
    service.list.mockReset().mockReturnValue(of([city('BLR'), city('DEL', { active: false, updatedBy: 'ops' })]));
    service.create.mockReset().mockReturnValue(of(city('NEW')));
    service.update.mockReset().mockReturnValue(of(city('BLR')));
    service.activate.mockReset().mockReturnValue(of(city('DEL')));
    service.deactivate.mockReset().mockReturnValue(of(city('BLR')));
    errors.notify.mockClear();
    errors.fieldErrorsFor.mockReset().mockReturnValue([]);
    notifier.success.mockClear();
    await TestBed.configureTestingModule({
      declarations: [ConfigCities],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ConfigCitiesService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
  });

  afterEach(() => vi.useRealTimers());

  function create(): ConfigCities {
    const fixture = TestBed.createComponent(ConfigCities);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads cities, counts and filters by name', () => {
    const c = create();
    expect(c.cities()).toHaveLength(2);
    expect(c.activeCount()).toBe(1);
    expect(c.statCards().map((s) => s.value)).toEqual([2, 1, 1]);
    c.onQuery({ target: { value: 'del' } } as unknown as Event);
    expect(c.visible().map((x) => x.code)).toEqual(['DEL']);
    expect(c.statusLabel(city('X'))).toBeTruthy();
    const cell = (k: string, row: CityView): string | undefined => c.columns.find((x) => x.key === k)?.render?.(row);
    expect(cell('name', city('BLR'))).toBe('City BLR · BLR');
    expect(cell('updatedAt', city('DEL', { updatedBy: 'ops' }))).toContain('ops');
    expect(cell('updatedAt', city('BLR'))).toContain('adminShared.fields.none');
    expect(cell('active', city('BLR'))).toBeTruthy();
  });

  it('reloads with the active-only switch and reports a load failure', () => {
    const c = create();
    c.onActiveOnly({ target: { checked: true } } as unknown as Event);
    expect(service.list).toHaveBeenLastCalledWith(true);
    service.list.mockReturnValue(throwError(() => new Error('x')));
    c.setActiveOnly(false);
    expect(c.loadError()).toBe('failed');
  });

  it('creates a city; invalid form is not sent; code is upper-cased', () => {
    const c = create();
    c.openCreate();
    c.save();
    expect(service.create).not.toHaveBeenCalled();
    c.form.patchValue({ code: 'new', name: 'New', timezone: 'Asia/Kolkata' });
    c.upperCode();
    expect(c.form.controls.code.value).toBe('NEW');
    c.save();
    expect(service.create).toHaveBeenCalledWith({ code: 'NEW', name: 'New', timezone: 'Asia/Kolkata', ...EMPTY_AREA });
    expect(notifier.success).toHaveBeenCalled();
    expect(c.drawerOpen()).toBe(false);
    vi.runAllTimers();
  });

  it('rejects an unknown timezone and a blank name', () => {
    const c = create();
    c.openCreate();
    c.form.patchValue({ code: 'NEW', name: '   ', timezone: 'Mars/Base' });
    expect(c.form.controls.timezone.hasError('timezone')).toBe(true);
    expect(c.form.controls.name.hasError('required')).toBe(true);
  });

  it('edits a city (code locked) and respects canUpdate and the saving lock', () => {
    const c = create();
    c.openEdit(city('BLR'));
    expect(c.form.controls.code.disabled).toBe(true);
    c.form.patchValue({ name: '  Bengaluru ' });
    c.save();
    expect(service.update).toHaveBeenCalledWith('BLR', { name: 'Bengaluru', timezone: 'Asia/Kolkata', ...EMPTY_AREA });
    c.saving.set(true);
    c.drawerOpen.set(true);
    c.closeDrawer();
    expect(c.drawerOpen()).toBe(true);
    c.saving.set(false);
    c.closeDrawer();
    expect(c.drawerOpen()).toBe(false);
    vi.runAllTimers();
  });

  it('does not open the editor without the update privilege', () => {
    access.grant([]);
    const c = create();
    c.openEdit(city('BLR'));
    expect(c.drawerOpen()).toBe(false);
  });

  it('maps field errors, else notifies', () => {
    const c = create();
    service.create.mockReturnValue(throwError(() => new Error('x')));
    c.openCreate();
    c.form.patchValue({ code: 'NEW', name: 'N' });
    errors.fieldErrorsFor.mockReturnValue([{ field: 'code', message: 'taken' }]);
    c.save();
    expect(c.form.controls.code.errors).toEqual({ server: 'taken' });
    c.form.controls.code.setErrors(null);
    errors.fieldErrorsFor.mockReturnValue([]);
    c.save();
    expect(errors.notify).toHaveBeenCalled();
  });

  it('activates and deactivates through the inline confirmation, with failure reporting', () => {
    const c = create();
    c.toggleActive(city('BLR'));
    expect(c.pending()?.variant).toBe('warning');
    c.cancelPending();
    c.toggleActive(city('BLR'));
    c.confirmPending();
    expect(service.deactivate).toHaveBeenCalledWith('BLR');
    c.toggleActive(city('DEL', { active: false }));
    expect(c.pending()?.variant).toBe('primary');
    c.confirmPending();
    expect(service.activate).toHaveBeenCalledWith('DEL');
    service.activate.mockReturnValue(throwError(() => new Error('x')));
    c.toggleActive(city('DEL', { active: false }));
    c.confirmPending();
    expect(errors.notify).toHaveBeenCalled();
    c.busyCode.set('X');
    c.toggleActive(city('BLR'));
    expect(c.pending()).toBeNull();
    vi.runAllTimers();
  });

  it('shows the add button and per-row actions only for granted privileges', () => {
    const fixture = TestBed.createComponent(ConfigCities);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const text = (): string => root.textContent ?? '';
    expect(text()).toContain('adminConfigCities.add');
    access.grant([]);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(text()).not.toContain('adminConfigCities.add');
  });
  describe('service area', () => {
    const SQUARE: [number, number][] = [[17.1, 78.1], [17.1, 78.3], [17.3, 78.3], [17.3, 78.1]];

    it('labels tier, status and area in the list with raw fallbacks', () => {
      const c = create();
      const cell = (k: string, row: CityView): string | undefined => c.columns.find((x) => x.key === k)?.render?.(row);
      expect(cell('tier', city('A', { tier: 'METRO' }))).toBe('adminConfigCities.tiers.METRO');
      expect(cell('tier', city('A', { tier: 'MEGA' }))).toBe('MEGA');
      expect(cell('tier', city('A'))).toBe('adminShared.fields.none');
      expect(cell('serviceStatus', city('A'))).toBe('adminConfigCities.serviceStatuses.LIVE');
      expect(cell('serviceStatus', city('A', { serviceStatus: 'ODD' }))).toBe('ODD');
      expect(cell('serviceArea', city('A', { boundary: SQUARE }))).toBe('adminConfigCities.area.boundary');
      expect(cell('serviceArea', city('A', { centerLat: 1, centerLng: 2, serviceRadiusKm: 5 }))).toBe('adminConfigCities.area.circle');
      expect(cell('serviceArea', city('A'))).toBe('adminConfigCities.area.none');
      expect(c.serviceStatusTone('PAUSED')).toBe('warning');
      expect(c.serviceStatusTone(null)).toBe('success');
    });

    it('opens an existing city with its area, draws it and fits the map to it', () => {
      service.list.mockReturnValue(of([city('HYD', { boundary: SQUARE }), city('VJA', { boundary: [[16, 80], [16, 81], [17, 81]] })]));
      const c = create();
      c.openEdit(city('HYD', { tier: 'METRO', serviceStatus: 'PAUSED', boundary: JSON.stringify(SQUARE), centerLat: 17.2, centerLng: 78.2, serviceRadiusKm: 12, locationId: 'L1' }));
      expect(c.form.getRawValue()).toMatchObject({ tier: 'METRO', serviceStatus: 'PAUSED', centerLat: 17.2, centerLng: 78.2, serviceRadiusKm: 12, locationId: 'L1' });
      expect(c.boundary()).toEqual(SQUARE);
      expect(c.mapFit()).toEqual(SQUARE);
      const kinds = c.mapShapes().map((s) => s.kind);
      expect(kinds.filter((k) => k === 'polygon')).toHaveLength(2); // the other city + this boundary
      expect(kinds).toContain('circle');
      expect(kinds.filter((k) => k === 'marker')).toHaveLength(5); // 4 points + centre
      vi.runAllTimers();
    });

    it('fits a city without a boundary to its circle, and a city without an area to the default view', () => {
      const c = create();
      c.openEdit(city('A', { centerLat: 17, centerLng: 78, serviceRadiusKm: 10 }));
      expect(c.mapFit()).toHaveLength(4);
      c.openEdit(city('B', { centerLat: 17, centerLng: 78 }));
      expect(c.mapFit()).toHaveLength(4);
      c.openEdit(city('C'));
      expect(c.mapFit()).toEqual([]);
      expect(c.mapCenter).toEqual([17.385, 78.4867]);
      vi.runAllTimers();
    });

    it('draws a boundary and sets the centre with map clicks', () => {
      const c = create();
      c.openCreate();
      c.onMapClick([1.12345678, 2]);
      c.onMapClick([1, 3]);
      expect(c.boundaryError()).toBe('adminConfigCities.map.errors.tooFewPoints');
      c.onMapClick([2, 3]);
      expect(c.boundary()).toEqual([[1.123457, 2], [1, 3], [2, 3]]);
      expect(c.boundaryError()).toBeNull();
      c.centreOnBoundary();
      expect(c.form.getRawValue().centerLat).toBeCloseTo(1.374486, 5);
      c.setMapMode('centre');
      c.onMapClick([5, 6]);
      expect(c.form.getRawValue()).toMatchObject({ centerLat: 5, centerLng: 6 });
      expect(c.boundary()).toHaveLength(3);
      c.clearCentre();
      expect(c.form.getRawValue().centerLat).toBeNull();
      c.setMapMode('boundary');
      c.removeLastPoint();
      expect(c.boundary()).toHaveLength(2);
      c.clearBoundary();
      expect(c.boundary()).toEqual([]);
      c.centreOnBoundary();
      expect(c.form.getRawValue().centerLat).toBeNull();
      // no clicks while saving, and never beyond the point limit
      c.saving.set(true);
      c.onMapClick([1, 1]);
      expect(c.boundary()).toEqual([]);
      c.saving.set(false);
      c.boundary.set(Array.from({ length: 500 }, (_, i) => [i / 1000, 1] as [number, number]));
      c.onMapClick([9, 9]);
      expect(c.boundary()).toHaveLength(500);
      vi.runAllTimers();
    });

    it('saves the area with the city and blocks an invalid area', () => {
      const c = create();
      c.openCreate();
      c.form.patchValue({ code: 'HYD', name: 'Hyderabad', tier: 'METRO', serviceStatus: 'COMING_SOON', serviceRadiusKm: 15, centerLat: 17.4 });
      c.save();
      expect(c.form.hasError('centreIncomplete')).toBe(true);
      expect(service.create).not.toHaveBeenCalled();
      c.form.patchValue({ centerLng: 78.5 });
      c.boundary.set([[1, 1], [1, 2]]);
      c.save();
      expect(service.create).not.toHaveBeenCalled();
      c.boundary.set([[1, 1], [1, 2], [2, 2]]);
      c.form.patchValue({ serviceRadiusKm: 500 });
      c.save();
      expect(service.create).not.toHaveBeenCalled();
      c.form.patchValue({ serviceRadiusKm: 15, locationId: ' loc ' });
      c.save();
      expect(service.create).toHaveBeenCalledWith({
        code: 'HYD', name: 'Hyderabad', timezone: 'Asia/Kolkata', tier: 'METRO', serviceStatus: 'COMING_SOON',
        centerLat: 17.4, centerLng: 78.5, serviceRadiusKm: 15, boundary: [[1, 1], [1, 2], [2, 2]], locationId: 'loc',
      });
      vi.runAllTimers();
    });

    it('offers the dispatch tab only for a saved city', () => {
      const c = create();
      c.openCreate();
      c.selectFormTab('dispatch');
      expect(c.formTab()).toBe('details');
      c.openEdit(city('HYD'));
      c.selectFormTab('dispatch');
      expect(c.formTab()).toBe('dispatch');
      c.selectFormTab('details');
      expect(c.formTab()).toBe('details');
      vi.runAllTimers();
    });
  });
});
