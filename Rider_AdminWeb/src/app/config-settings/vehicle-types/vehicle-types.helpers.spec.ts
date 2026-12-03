import { availableInCity, filterVehicleTypes, hasCitySwitch, sortVehicleTypes, vehicleTypePatch } from './vehicle-types.helpers';
import { CitySwitchView, VehicleTypeFormValue, VehicleTypeView } from './vehicle-types.models';

const type = (code: string, over: Partial<VehicleTypeView> = {}): VehicleTypeView => ({
  code,
  name: `Type ${code}`,
  category: 'FOUR_WHEELER',
  passengerCapacity: 4,
  airConditioned: false,
  icon: null,
  sortOrder: 0,
  active: true,
  availableInCity: null,
  shared: true,
  createdBy: null,
  updatedBy: null,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
  ...over,
});

const sw = (cityCode: string, enabled: boolean): CitySwitchView => ({ cityCode, enabled, updatedBy: null, updatedAt: '2026-01-01T00:00:00Z' });

const form = (over: Partial<VehicleTypeFormValue> = {}): VehicleTypeFormValue => ({
  code: 'AUTO',
  name: 'Type AUTO',
  category: 'FOUR_WHEELER',
  passengerCapacity: 4,
  airConditioned: false,
  icon: '',
  sortOrder: 0,
  active: true,
  ...over,
});

describe('vehicle type helpers', () => {
  it('a city follows the type default until it has its own switch, which wins in both directions', () => {
    const on = type('AUTO', { active: true });
    const off = type('CAB_XL', { active: false });

    expect(availableInCity(on, [], 'BLR')).toBe(true);
    expect(availableInCity(off, [], 'BLR')).toBe(false);
    expect(availableInCity(off, [sw('BLR', true)], 'BLR')).toBe(true);
    expect(availableInCity(on, [sw('DEL', false)], 'DEL')).toBe(false);
    // another city's switch does not apply
    expect(availableInCity(on, [sw('DEL', false)], 'BLR')).toBe(true);
  });

  it('tells whether a city has its own switch', () => {
    expect(hasCitySwitch([sw('BLR', false)], 'BLR')).toBe(true);
    expect(hasCitySwitch([sw('BLR', false)], 'DEL')).toBe(false);
    expect(hasCitySwitch([], 'BLR')).toBe(false);
  });

  it('sorts by display order, then name, without changing the input', () => {
    const input = [type('B', { sortOrder: 20, name: 'Bike' }), type('A', { sortOrder: 10, name: 'Auto' }), type('C', { sortOrder: 10, name: 'Ace' })];
    const sorted = sortVehicleTypes(input);

    expect(sorted.map((t) => t.code)).toEqual(['C', 'A', 'B']);
    expect(input.map((t) => t.code)).toEqual(['B', 'A', 'C']);
  });

  it('filters on code and name, ignoring case and blanks', () => {
    const all = [type('CAB_XL', { name: 'Cab XL' }), type('BIKE', { name: 'Bike' })];

    expect(filterVehicleTypes(all, '  ').length).toBe(2);
    expect(filterVehicleTypes(all, 'xl').map((t) => t.code)).toEqual(['CAB_XL']);
    expect(filterVehicleTypes(all, 'BIK').map((t) => t.code)).toEqual(['BIKE']);
    expect(filterVehicleTypes(all, 'zzz')).toEqual([]);
  });

  it('builds a patch from the changed fields only and an empty one when nothing changed', () => {
    const saved = type('AUTO', { name: 'Auto', passengerCapacity: 3, icon: 'auto', sortOrder: 30 });

    expect(vehicleTypePatch(saved, form({ name: 'Auto', passengerCapacity: 3, icon: 'auto', sortOrder: 30 }))).toEqual({});
    expect(vehicleTypePatch(saved, form({ name: ' Auto Rickshaw ', passengerCapacity: 4, airConditioned: true, icon: '', sortOrder: 5, active: false })))
      .toEqual({ name: 'Auto Rickshaw', passengerCapacity: 4, airConditioned: true, icon: '', sortOrder: 5, active: false });
  });

  it('ignores a cleared number field instead of sending null', () => {
    const saved = type('AUTO', { passengerCapacity: 3, sortOrder: 30, icon: null });

    expect(vehicleTypePatch(saved, form({ name: 'Type AUTO', passengerCapacity: null, sortOrder: null }))).toEqual({});
  });
});
