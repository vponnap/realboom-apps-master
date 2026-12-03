import { describe, expect, it } from 'vitest';
import { toFareVehicleOptions, withOfferedTypeRows } from './fare-vehicle-types.helpers';

const type = (code: string, name: string, sortOrder: number) => ({ code, name, sortOrder }) as never;

describe('fare vehicle type helpers', () => {
  it('orders by the catalogue order and keeps a built-in type on its translation key', () => {
    const options = toFareVehicleOptions([type('SUV_XL', 'Family SUV', 3), type('BIKE', 'Bike', 1)], { BIKE: 'fleet.vehicleTypes.bike' });
    expect(options).toEqual([{ value: 'BIKE', labelKey: 'fleet.vehicleTypes.bike' }, { value: 'SUV_XL', label: 'Family SUV' }]);
  });

  it('remembers whether each type is on: the city state when asked for a city, else the default', () => {
    const options = toFareVehicleOptions([
      { code: 'BIKE', name: 'Bike', sortOrder: 1, active: true, availableInCity: null },
      { code: 'SCOOTY', name: 'Scooty', sortOrder: 2, active: false, availableInCity: null },
      { code: 'AUTO', name: 'Auto', sortOrder: 3, active: true, availableInCity: false },
      { code: 'CAB_XL', name: 'Cab XL', sortOrder: 4, active: false, availableInCity: true },
    ] as never, {});

    expect(options.map((o) => [o.value, o.offered])).toEqual([['BIKE', true], ['SCOOTY', false], ['AUTO', false], ['CAB_XL', true]]);
  });

  it('leaves it unknown when the type says neither', () => {
    expect(toFareVehicleOptions([type('X_TYPE', 'X', 1)], {})[0].offered).toBeUndefined();
  });

  it('falls back to the code when a type has no name, and breaks order ties by code', () => {
    const options = toFareVehicleOptions([type('B_TYPE', '', 1), type('A_TYPE', 'A', 1)], {});
    expect(options.map((o) => o.value)).toEqual(['A_TYPE', 'B_TYPE']);
    expect(options[1].label).toBe('B_TYPE');
  });

  it('adds a row for each offered type and keeps rates of types not on offer', () => {
    const rows = withOfferedTypeRows({ BIKE: { base: 20 }, SUV_XL: { base: 90 } }, [{ value: 'AUTO' }, { value: 'SUV_XL' }], { base: 0 });
    expect(rows).toEqual({ BIKE: { base: 20 }, AUTO: { base: 0 }, SUV_XL: { base: 90 } });
  });
});
