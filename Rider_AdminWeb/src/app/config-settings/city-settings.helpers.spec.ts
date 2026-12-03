import { partial } from '../../testing/component-test.helpers';
import { CITY_DISPATCH_SETTINGS } from './city-settings.constants';
import {
  formatSteps,
  formatVehicleSteps,
  numericSetting,
  parseStepsJson,
  parseStepsText,
  parseVehicleStepsJson,
  resolveCitySetting,
  settingLabelKey,
  stepsError,
  vehicleRowsError,
  vehicleRowsToPayload,
} from './city-settings.helpers';
import { CitySettingRow } from './city-settings.models';
import { SettingDefinition, SettingDetailView, SettingValue } from './settings/config-settings.models';

const DEF = CITY_DISPATCH_SETTINGS[0];
const definition = partial<SettingDefinition>({ key: DEF.key, valueType: 'JSON', defaultValue: '[5,10,20]', cityOverridable: true, risk: 'HIGH' });
const value = (over: Partial<SettingValue>): SettingValue => partial<SettingValue>({ scopeType: 'CITY', cityCode: 'HYD', value: '[2,4,6]', pending: null, ...over });
const detail = (over: Partial<SettingDetailView>): SettingDetailView =>
  partial<SettingDetailView>({ definition, globalValue: null, effectiveGlobal: null, cityOverrides: [], recentChanges: [], ...over });

describe('city settings helpers', () => {
  describe('resolveCitySetting', () => {
    it('prefers the city override, then the global value, then the default', () => {
      const city = resolveCitySetting(DEF, detail({ cityOverrides: [value({})], globalValue: value({ scopeType: 'GLOBAL', cityCode: null, value: '[5]' }) }), 'HYD');
      expect(city).toMatchObject({ source: 'CITY', effective: '[2,4,6]' });

      const global = resolveCitySetting(DEF, detail({ cityOverrides: [value({ cityCode: 'BLR' })], globalValue: value({ value: '[5]' }), effectiveGlobal: '[5,9]' }), 'HYD');
      expect(global).toMatchObject({ source: 'GLOBAL', effective: '[5,9]', cityValue: null });
      expect(resolveCitySetting(DEF, detail({ globalValue: value({ value: '[5]' }) }), 'HYD').effective).toBe('[5]');

      expect(resolveCitySetting(DEF, detail({}), 'HYD')).toMatchObject({ source: 'DEFAULT', effective: '[5,10,20]' });
      expect(resolveCitySetting(DEF, detail({ effectiveGlobal: '[1]' }), 'HYD').effective).toBe('[1]');
    });

    it('keeps a pending city change and treats a value-less override as not set', () => {
      const pending = { action: 'SET', value: '[3]', effectiveFrom: null, reason: 'r', maker: 'm', changeRequestId: 'cr' };
      const row = resolveCitySetting(DEF, detail({ cityOverrides: [value({ value: null, pending })] }), 'HYD');
      expect(row.source).toBe('DEFAULT');
      expect(row.pending).toBe(pending);
      expect(row.cityValue).not.toBeNull();
    });

    it('describes a setting missing from the catalogue', () => {
      expect(resolveCitySetting(DEF, null, 'HYD')).toEqual({ def: DEF, definition: null, cityValue: null, effective: null, source: 'DEFAULT', pending: null });
    });
  });

  it('names known settings only', () => {
    expect(settingLabelKey('dispatch.searchRadiiKm')).toBe('adminConfigCities.settings.searchRadiiKm');
    expect(settingLabelKey('x.y')).toBeNull();
  });

  it('parses step text', () => {
    expect(parseStepsText('2, 4; 6  8')).toEqual([2, 4, 6, 8]);
    expect(parseStepsText('')).toEqual([]);
    expect(parseStepsText('2, x')).toBeNull();
  });

  it('validates steps: count, range, ascending, cap', () => {
    expect(stepsError([])?.key).toBe('adminConfigCities.dispatch.errors.stepsCount');
    expect(stepsError([1, 2, 3, 4, 5, 6, 7])?.key).toBe('adminConfigCities.dispatch.errors.stepsCount');
    expect(stepsError([0.4])?.key).toBe('adminConfigCities.dispatch.errors.stepsRange');
    expect(stepsError([51])?.params).toEqual({ min: 0.5, max: 50 });
    expect(stepsError([4, 4])?.key).toBe('adminConfigCities.dispatch.errors.stepsAscending');
    expect(stepsError([4, 2])?.key).toBe('adminConfigCities.dispatch.errors.stepsAscending');
    expect(stepsError([2, 4, 9], 8)).toEqual({ key: 'adminConfigCities.dispatch.errors.stepsAboveMax', params: { max: 8 } });
    expect(stepsError([2, 4, 8], 8)).toBeNull();
    expect(stepsError([2, 4, 9], 0)).toBeNull();
    expect(stepsError([0.5, 50])).toBeNull();
  });

  it('reads stored steps and per-vehicle steps', () => {
    expect(parseStepsJson('[2,"4",6]')).toEqual([2, 4, 6]);
    expect(parseStepsJson('{"a":1}')).toEqual([]);
    expect(parseStepsJson('oops')).toEqual([]);
    expect(parseStepsJson(null)).toEqual([]);
    expect(parseVehicleStepsJson('{"BIKE":[2,4],"SUV":"x"}')).toEqual([{ vehicleType: 'BIKE', steps: '2, 4' }, { vehicleType: 'SUV', steps: '' }]);
    expect(parseVehicleStepsJson('[1]')).toEqual([]);
    expect(parseVehicleStepsJson('null')).toEqual([]);
    expect(parseVehicleStepsJson('oops')).toEqual([]);
    expect(parseVehicleStepsJson(undefined)).toEqual([]);
  });

  it('validates per-vehicle rows and builds the payload', () => {
    expect(vehicleRowsError([])).toBeNull();
    expect(vehicleRowsError([{ vehicleType: ' ', steps: '2' }])).toEqual({ key: 'adminConfigCities.dispatch.errors.vehicleRequired', params: { row: 1 } });
    expect(vehicleRowsError([{ vehicleType: 'bike', steps: '2' }, { vehicleType: 'BIKE', steps: '3' }])?.key).toBe('adminConfigCities.dispatch.errors.vehicleDuplicate');
    expect(vehicleRowsError([{ vehicleType: 'BIKE', steps: '2, a' }])?.key).toBe('adminConfigCities.dispatch.errors.stepsNumber');
    expect(vehicleRowsError([{ vehicleType: 'BIKE', steps: '4, 2' }])).toEqual({
      key: 'adminConfigCities.dispatch.errors.vehicleRow',
      params: { row: 1, vehicle: 'BIKE' },
    });
    expect(vehicleRowsError([{ vehicleType: 'BIKE', steps: '2, 10' }], 8)?.key).toBe('adminConfigCities.dispatch.errors.vehicleRow');
    expect(vehicleRowsError([{ vehicleType: 'BIKE', steps: '2, 4' }])).toBeNull();
    expect(vehicleRowsToPayload([{ vehicleType: ' bike ', steps: '2, 4' }, { vehicleType: 'SUV', steps: 'x' }])).toEqual({ BIKE: [2, 4], SUV: [] });
  });

  it('formats steps and per-vehicle steps', () => {
    expect(formatSteps([2, 4, 6])).toBe('2 → 4 → 6');
    expect(formatVehicleSteps('{"BIKE":[2,4],"SUV":[5]}')).toBe('BIKE: 2 → 4; SUV: 5');
    expect(formatVehicleSteps('{}')).toBeNull();
  });

  it('reads a numeric effective value among rows', () => {
    const rows = [
      partial<CitySettingRow>({ def: { key: 'a', group: 'dispatch', editor: 'value' }, effective: '8' }),
      partial<CitySettingRow>({ def: { key: 'b', group: 'dispatch', editor: 'value' }, effective: 'x' }),
      partial<CitySettingRow>({ def: { key: 'c', group: 'dispatch', editor: 'value' }, effective: null }),
    ];
    expect(numericSetting(rows, 'a')).toBe(8);
    expect(numericSetting(rows, 'b')).toBeNull();
    expect(numericSetting(rows, 'c')).toBeNull();
    expect(numericSetting(rows, 'zz')).toBeNull();
  });
});
