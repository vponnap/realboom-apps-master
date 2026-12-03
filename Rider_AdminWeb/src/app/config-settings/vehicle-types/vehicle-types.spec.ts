import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { CityView } from '../cities/cities.models';
import { ConfigCitiesService } from '../cities/cities.service';
import { ConfigVehicleTypes } from './vehicle-types';
import { CitySwitchView, VehicleTypeView } from './vehicle-types.models';
import { ConfigVehicleTypesService } from './vehicle-types.service';

const ALL_PRIVILEGES = [
  'CONFIG_VEHICLE_TYPE_CREATE',
  'CONFIG_VEHICLE_TYPE_UPDATE',
  'CONFIG_VEHICLE_TYPE_DEACTIVATE_UPDATE',
  'CONFIG_VEHICLE_TYPE_CITY_LIST_READ',
  'CONFIG_VEHICLE_TYPE_CITY_UPDATE',
];

const vtype = (code: string, over: Partial<VehicleTypeView> = {}): VehicleTypeView =>
  partial<VehicleTypeView>({
    code,
    name: `Type ${code}`,
    category: 'FOUR_WHEELER',
    passengerCapacity: 4,
    airConditioned: false,
    icon: null,
    sortOrder: 0,
    active: true,
    shared: true,
    ...over,
  });

const city = (code: string): CityView => partial<CityView>({ code, name: `City ${code}`, active: true });
const sw = (cityCode: string, enabled: boolean): CitySwitchView => partial<CitySwitchView>({ cityCode, enabled });

describe('ConfigVehicleTypes screen', () => {
  const service = {
    list: vi.fn(),
    create: vi.fn(),
    update: vi.fn(),
    activate: vi.fn(),
    deactivate: vi.fn(),
    citySwitches: vi.fn(),
    setCitySwitch: vi.fn(),
  };
  const cityService = { list: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn(), fieldErrorsFor: vi.fn((): { field: string; message: string }[] => []) };
  const notifier = { success: vi.fn() };
  let access: PrivilegeStub;

  beforeEach(async () => {
    vi.useFakeTimers();
    access = new PrivilegeStub(ALL_PRIVILEGES);
    service.list.mockReset().mockReturnValue(
      of([vtype('CAB_XL', { name: 'Cab XL', sortOrder: 80, active: false, passengerCapacity: 6 }), vtype('BIKE', { name: 'Bike', sortOrder: 10, category: 'TWO_WHEELER', passengerCapacity: 1 })]),
    );
    service.create.mockReset().mockReturnValue(of(vtype('NEW')));
    service.update.mockReset().mockReturnValue(of(vtype('BIKE')));
    service.activate.mockReset().mockReturnValue(of(vtype('CAB_XL')));
    service.deactivate.mockReset().mockReturnValue(of(vtype('BIKE')));
    service.citySwitches.mockReset().mockReturnValue(of([sw('BLR', true)]));
    service.setCitySwitch.mockReset().mockImplementation((_code: string, cityCode: string, enabled: boolean) => of(sw(cityCode, enabled)));
    cityService.list.mockReset().mockReturnValue(of([city('BLR'), city('DEL')]));
    errors.notify.mockClear();
    errors.fieldErrorsFor.mockReset().mockReturnValue([]);
    notifier.success.mockClear();
    await TestBed.configureTestingModule({
      declarations: [ConfigVehicleTypes],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ConfigVehicleTypesService, useValue: service },
        { provide: ConfigCitiesService, useValue: cityService },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
  });

  afterEach(() => vi.useRealTimers());

  function create(): ConfigVehicleTypes {
    const fixture = TestBed.createComponent(ConfigVehicleTypes);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('shows translated column headings once the language is loaded, not the raw keys', () => {
    const translate = TestBed.inject(TranslateService);
    const c = create();
    expect(c.columns.find((x) => x.key === 'name')?.label).toBe('adminConfigVehicleTypes.name');

    translate.setTranslation('en', { adminConfigVehicleTypes: { name: 'Name', capacity: 'Passengers' } });
    translate.use('en');

    expect(c.columns.find((x) => x.key === 'name')?.label).toBe('Name');
    expect(c.columns.find((x) => x.key === 'capacity')?.label).toBe('Passengers');
  });

  it('loads the types ordered by display order and filters by name or code', () => {
    const c = create();

    expect(c.types()).toHaveLength(2);
    expect(c.visible().map((t) => t.code)).toEqual(['BIKE', 'CAB_XL']);
    c.setQuery('xl');
    expect(c.visible().map((t) => t.code)).toEqual(['CAB_XL']);
    const cell = (k: string, row: VehicleTypeView): string | undefined => c.columns.find((x) => x.key === k)?.render?.(row);
    expect(cell('name', vtype('BIKE', { name: 'Bike' }))).toBe('Bike · BIKE');
    expect(cell('capacity', vtype('CAB_XL', { passengerCapacity: 6 }))).toBe('6');
    expect(cell('category', vtype('BIKE', { category: 'TWO_WHEELER' }))).toBe('adminConfigVehicleTypes.categories.TWO_WHEELER');
    expect(cell('category', vtype('X', { category: 'SIX_WHEELER' }))).toBe('SIX_WHEELER');
    expect(cell('airConditioned', vtype('X', { airConditioned: true }))).toBe('adminConfigVehicleTypes.yes');
    expect(cell('active', vtype('X', { active: false }))).toBe('adminConfigVehicleTypes.defaultOff');
  });

  it('reports a load failure', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();

    expect(c.loadError()).toBe('failed');
    expect(c.loading()).toBe(false);
  });

  it('creates a type: an invalid form is not sent, the code is upper-cased, capacity must be in range', () => {
    const c = create();
    c.openCreate();
    c.save();
    expect(service.create).not.toHaveBeenCalled();

    c.form.patchValue({ code: 'cab_xl', name: ' Cab XL ', passengerCapacity: 21 });
    c.upperCode();
    expect(c.form.controls.code.value).toBe('CAB_XL');
    expect(c.form.controls.passengerCapacity.hasError('max')).toBe(true);
    c.form.patchValue({ passengerCapacity: 0 });
    expect(c.form.controls.passengerCapacity.hasError('min')).toBe(true);

    c.form.patchValue({ passengerCapacity: 6, airConditioned: true, icon: ' cab-xl ', sortOrder: 80, active: false, category: 'FOUR_WHEELER' });
    c.save();

    expect(service.create).toHaveBeenCalledWith({
      code: 'CAB_XL',
      name: ' Cab XL ',
      category: 'FOUR_WHEELER',
      passengerCapacity: 6,
      airConditioned: true,
      icon: 'cab-xl',
      sortOrder: 80,
      active: false,
    });
    expect(notifier.success).toHaveBeenCalled();
    expect(c.drawerOpen()).toBe(false);
    vi.runAllTimers();
  });

  it('rejects a code that is not capital letters, digits and underscores starting with a letter', () => {
    const c = create();
    c.openCreate();
    for (const bad of ['9BAD', 'A', 'has space', 'lower']) {
      c.form.controls.code.setValue(bad);
      expect(c.form.controls.code.hasError('pattern')).toBe(true);
    }
    c.form.controls.code.setValue('CAB_XL');
    expect(c.form.controls.code.valid).toBe(true);
  });

  it('edits a type with the code and category locked and sends only what changed', () => {
    const c = create();
    c.openEdit(vtype('BIKE', { name: 'Bike', passengerCapacity: 1 }));

    expect(c.form.controls.code.disabled).toBe(true);
    expect(c.form.controls.category.disabled).toBe(true);
    c.form.patchValue({ passengerCapacity: 2 });
    c.save();

    expect(service.update).toHaveBeenCalledWith('BIKE', { passengerCapacity: 2 });
    expect(notifier.success).toHaveBeenCalled();
    vi.runAllTimers();
  });

  it('closes without a request when nothing was changed', () => {
    const c = create();
    c.openEdit(vtype('BIKE', { name: 'Type BIKE' }));
    c.save();

    expect(service.update).not.toHaveBeenCalled();
    expect(c.drawerOpen()).toBe(false);
    vi.runAllTimers();
  });

  it('does not close while saving and does not open the editor without the update privilege', () => {
    const c = create();
    c.openCreate();
    c.saving.set(true);
    c.closeDrawer();
    expect(c.drawerOpen()).toBe(true);
    c.saving.set(false);
    c.closeDrawer();
    expect(c.drawerOpen()).toBe(false);
    vi.runAllTimers();

    access.grant([]);
    const readOnly = create();
    readOnly.openEdit(vtype('BIKE'));
    expect(readOnly.drawerOpen()).toBe(false);
  });

  it('maps server field errors onto the form, otherwise notifies', () => {
    service.create.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.openCreate();
    c.form.patchValue({ code: 'TAKEN', name: 'Taken' });
    errors.fieldErrorsFor.mockReturnValue([{ field: 'code', message: 'taken' }]);
    c.save();
    expect(c.form.controls.code.errors).toEqual({ server: 'taken' });

    c.form.controls.code.setErrors(null);
    errors.fieldErrorsFor.mockReturnValue([]);
    c.save();
    expect(errors.notify).toHaveBeenCalled();
  });

  it('switches the default off through deactivate and on through activate, after an inline confirmation', () => {
    const c = create();
    c.toggleActive(vtype('BIKE', { active: true }));
    expect(c.pending()?.variant).toBe('warning');
    c.cancelPending();
    expect(service.deactivate).not.toHaveBeenCalled();

    c.toggleActive(vtype('BIKE', { active: true }));
    c.confirmPending();
    expect(service.deactivate).toHaveBeenCalledWith('BIKE');

    c.toggleActive(vtype('CAB_XL', { active: false }));
    expect(c.pending()?.variant).toBe('primary');
    c.confirmPending();
    expect(service.activate).toHaveBeenCalledWith('CAB_XL');

    service.activate.mockReturnValue(throwError(() => new Error('x')));
    c.toggleActive(vtype('CAB_XL', { active: false }));
    c.confirmPending();
    expect(errors.notify).toHaveBeenCalled();
    vi.runAllTimers();
  });

  it('ignores a toggle while another is running or when the matching privilege is missing', () => {
    const c = create();
    c.busyCode.set('X');
    c.toggleActive(vtype('BIKE'));
    expect(c.pending()).toBeNull();

    access.grant(['CONFIG_VEHICLE_TYPE_UPDATE']);
    const noDeactivate = create();
    expect(noDeactivate.canToggle(vtype('BIKE', { active: true }))).toBe(false);
    expect(noDeactivate.canToggle(vtype('CAB_XL', { active: false }))).toBe(true);
  });

  describe('city switches', () => {
    it('shows each active city with the type default unless it has its own switch', () => {
      const c = create();
      c.openEdit(vtype('CAB_XL', { active: false }));

      expect(c.cities().map((x) => x.code)).toEqual(['BLR', 'DEL']);
      expect(c.cityAvailable('BLR')).toBe(true);
      expect(c.cityOverrides('BLR')).toBe(true);
      expect(c.cityAvailable('DEL')).toBe(false);
      expect(c.cityOverrides('DEL')).toBe(false);
    });

    it('turns a city on or off for itself and keeps one switch per city', () => {
      const c = create();
      c.openEdit(vtype('CAB_XL', { active: false }));

      c.toggleCity(city('DEL'));
      expect(service.setCitySwitch).toHaveBeenCalledWith('CAB_XL', 'DEL', true);
      expect(c.cityAvailable('DEL')).toBe(true);
      c.toggleCity(city('BLR'));
      expect(service.setCitySwitch).toHaveBeenLastCalledWith('CAB_XL', 'BLR', false);
      expect(c.cityAvailable('BLR')).toBe(false);
      expect(c.switches().filter((s) => s.cityCode === 'BLR')).toHaveLength(1);
      expect(notifier.success).toHaveBeenCalledTimes(2);
    });

    it('reports a failed switch and leaves the state as it was', () => {
      service.setCitySwitch.mockReturnValue(throwError(() => new Error('x')));
      const c = create();
      c.openEdit(vtype('CAB_XL', { active: false }));
      c.toggleCity(city('DEL'));

      expect(errors.notify).toHaveBeenCalled();
      expect(c.cityAvailable('DEL')).toBe(false);
      expect(c.busyCity()).toBeNull();
    });

    it('does nothing without the city privilege and loads nothing without the view privilege', () => {
      access.grant(['CONFIG_VEHICLE_TYPE_UPDATE', 'CONFIG_VEHICLE_TYPE_CITY_LIST_READ']);
      const noSwitch = create();
      noSwitch.openEdit(vtype('CAB_XL', { active: false }));
      noSwitch.toggleCity(city('DEL'));
      expect(service.setCitySwitch).not.toHaveBeenCalled();

      service.citySwitches.mockClear();
      cityService.list.mockClear();
      access.grant(['CONFIG_VEHICLE_TYPE_UPDATE']);
      const noView = create();
      noView.openEdit(vtype('CAB_XL', { active: false }));
      expect(service.citySwitches).not.toHaveBeenCalled();
      expect(cityService.list).not.toHaveBeenCalled();
      expect(noView.cities()).toEqual([]);
    });

    it('survives the city list or the switches failing to load', () => {
      cityService.list.mockReturnValue(throwError(() => new Error('x')));
      service.citySwitches.mockReturnValue(throwError(() => new Error('x')));
      const c = create();
      c.openEdit(vtype('CAB_XL', { active: false }));

      expect(c.cities()).toEqual([]);
      expect(c.switches()).toEqual([]);
      expect(c.citiesLoading()).toBe(false);
    });

    it('a new type has no city panel data', () => {
      const c = create();
      c.openEdit(vtype('CAB_XL', { active: false }));
      c.closeDrawer();
      c.openCreate();

      expect(c.editing()).toBeNull();
      expect(c.switches()).toEqual([]);
      expect(c.cityAvailable('BLR')).toBe(false);
    });
  });
});
