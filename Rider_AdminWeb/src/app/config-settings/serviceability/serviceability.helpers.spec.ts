import { buildEstimateRequest, orderedSettingKeys, rawSettingText, settingDisplayText } from './serviceability.helpers';

const t = (key: string): string => `t:${key}`;

describe('serviceability helpers', () => {
  it('turns any value into its stored text', () => {
    expect(rawSettingText(null)).toBe('');
    expect(rawSettingText(undefined)).toBe('');
    expect(rawSettingText('a')).toBe('a');
    expect(rawSettingText([2, 4])).toBe('[2,4]');
    expect(rawSettingText(true)).toBe('true');
  });

  it('shows radius steps, vehicle steps, flags, enum labels and raw values', () => {
    expect(settingDisplayText('dispatch.searchRadiiKm', { value: [2, 4, 6], source: 'CITY' }, t)).toBe('2 → 4 → 6 km');
    expect(settingDisplayText('dispatch.searchRadiiKm', { value: 'bad', source: 'CITY' }, t)).toBe('bad');
    expect(settingDisplayText('dispatch.searchRadiiKmByVehicleType', { value: { BIKE: [2] }, source: 'GLOBAL' }, t)).toBe('BIKE: 2');
    expect(settingDisplayText('dispatch.searchRadiiKmByVehicleType', { value: {}, source: 'GLOBAL' }, t)).toBe('t:adminConfigCities.dispatch.noVehicleSteps');
    expect(settingDisplayText('ride.serviceability.enforce', { value: true, source: 'DEFAULT' }, t)).toBe('t:adminConfigSettings.value.enabled');
    expect(settingDisplayText('ride.serviceability.enforce', { value: 'false', source: 'DEFAULT' }, t)).toBe('t:adminConfigSettings.value.disabled');
    expect(settingDisplayText('ride.dropOutsideArea', { value: 'BLOCK', source: 'CITY' }, t)).toBe('t:adminConfigCities.dropOutsideArea.BLOCK');
    expect(settingDisplayText('ride.dropOutsideArea', { value: 'NEW', source: 'CITY' }, t)).toBe('NEW');
    expect(settingDisplayText('pricing.nightStart', { value: '22:00', source: 'GLOBAL' }, t)).toBe('22:00');
    expect(settingDisplayText('x', { value: null, source: 'DEFAULT' }, t)).toBe('t:adminShared.fields.none');
  });

  it('orders known settings first, then the rest alphabetically', () => {
    expect(orderedSettingKeys(['z.other', 'pricing.zones.enabled', 'a.other', 'dispatch.searchRadiiKm'])).toEqual([
      'dispatch.searchRadiiKm', 'pricing.zones.enabled', 'a.other', 'z.other',
    ]);
  });

  it('builds the estimate body with rounded points, optional drop and city', () => {
    const input = { vehicleType: 'BIKE', distanceKm: 5, durationMinutes: 12 };
    expect(buildEstimateRequest([17.1234567, 78.1], null, input, null)).toEqual({
      pickupLat: 17.123457, pickupLng: 78.1, distanceKm: 5, durationMinutes: 12, vehicleType: 'BIKE',
    });
    expect(buildEstimateRequest([1, 2], [3.00000049, 4], input, 'HYD')).toEqual({
      pickupLat: 1, pickupLng: 2, dropLat: 3, dropLng: 4, distanceKm: 5, durationMinutes: 12, vehicleType: 'BIKE', cityCode: 'HYD',
    });
  });
});
