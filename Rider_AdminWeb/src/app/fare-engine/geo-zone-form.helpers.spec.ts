import {
  defaultZoneDraft,
  hasActiveSurge,
  toVehicleTypes,
  zoneAreaFieldsFromApi,
  zoneDraftError,
  zoneDraftOf,
  zoneDraftToRequest,
} from './geo-zone-form.helpers';

describe('geo-zone form helpers', () => {
  it('starts a blank draft with the backend defaults', () => {
    expect(defaultZoneDraft()).toEqual({
      city: '', zoneType: 'OTHER', pickupFee: '', dropFee: '', vehicleTypes: [], pickupAllowed: true, priority: '0', queueEnabled: false,
    });
  });

  it('reads vehicle types from arrays and comma lists', () => {
    expect(toVehicleTypes(['bike', ' auto '])).toEqual(['BIKE', 'AUTO']);
    expect(toVehicleTypes('BIKE, ,suv')).toEqual(['BIKE', 'SUV']);
    expect(toVehicleTypes(null)).toEqual([]);
  });

  it('reads the area fields in both naming styles with defaults', () => {
    expect(zoneAreaFieldsFromApi({ city: 'HYD', zoneType: 'AIRPORT', pickupFee: { code: 'AED', value: 50 }, dropFee: '20', vehicleTypes: 'BIKE', pickupAllowed: false,
      priority: 5, queueEnabled: true, surgeMultiplier: 1.5, surgeExpiresAt: '2030-01-01T00:00:00Z' })).toEqual({
      city: 'HYD', zone_type: 'AIRPORT', pickup_fee: 50, drop_fee: 20, currency: 'AED', vehicle_types: ['BIKE'], pickup_allowed: false,
      priority: 5, queue_enabled: true, surge_multiplier: 1.5, surge_expires_at: '2030-01-01T00:00:00Z',
    });
    expect(zoneAreaFieldsFromApi({ zone_type: 'MALL', pickup_fee: 'x', pickup_allowed: true, surge_multiplier: 'y' })).toMatchObject({
      city: '', zone_type: 'MALL', pickup_fee: 0, pickup_allowed: true, surge_multiplier: 1, surge_expires_at: null,
    });
    expect(zoneAreaFieldsFromApi({})).toEqual({
      city: '', zone_type: 'OTHER', pickup_fee: 0, drop_fee: 0, currency: '', vehicle_types: [], pickup_allowed: true,
      priority: 0, queue_enabled: false, surge_multiplier: null, surge_expires_at: null,
    });
  });

  it('turns saved fields into a draft and back into a request', () => {
    const fields = zoneAreaFieldsFromApi({ city: 'HYD', zoneType: 'AIRPORT', pickupFee: 50, vehicleTypes: ['BIKE'], priority: 3, queueEnabled: true });
    const draft = zoneDraftOf(fields);
    expect(draft).toEqual({ city: 'HYD', zoneType: 'AIRPORT', pickupFee: '50', dropFee: '', vehicleTypes: ['BIKE'], pickupAllowed: true, priority: '3', queueEnabled: true });
    expect(zoneDraftToRequest({ ...draft, city: ' HYD ', dropFee: 12.5, priority: 4.7 }, 'INR')).toEqual({
      city: 'HYD', zoneType: 'AIRPORT', pickupFee: { code: 'INR', value: 50 }, dropFee: { code: 'INR', value: 12.5 }, vehicleTypes: ['BIKE'], pickupAllowed: true, priority: 4, queueEnabled: true,
    });
    expect(zoneDraftOf({ ...fields, zone_type: '', priority: undefined as unknown as number, vehicle_types: undefined as unknown as string[], city: undefined as unknown as string }))
      .toMatchObject({ zoneType: 'OTHER', priority: '0', vehicleTypes: [], city: '' });
  });

  it('takes the currency from the base override when the fees name none', () => {
    expect(zoneAreaFieldsFromApi({ pickupFee: 5, baseFareOverride: { code: 'usd', value: 3 } }).currency).toBe('USD');
  });

  it('validates fees, priority and type', () => {
    expect(zoneDraftError(defaultZoneDraft())).toBe('');
    expect(zoneDraftError({ ...defaultZoneDraft(), pickupFee: -1 })).toBe('adminFareEngine.zone.errors.fee');
    expect(zoneDraftError({ ...defaultZoneDraft(), dropFee: 'abc' })).toBe('adminFareEngine.zone.errors.fee');
    expect(zoneDraftError({ ...defaultZoneDraft(), priority: '1.5' })).toBe('adminFareEngine.zone.errors.priority');
    expect(zoneDraftError({ ...defaultZoneDraft(), priority: 2000 })).toBe('adminFareEngine.zone.errors.priority');
    expect(zoneDraftError({ ...defaultZoneDraft(), priority: '' })).toBe('');
    expect(zoneDraftError({ ...defaultZoneDraft(), zoneType: 'MOON' })).toBe('adminFareEngine.zone.errors.zoneType');
  });

  it('tells whether a zone surge is still running', () => {
    const now = Date.parse('2030-01-01T00:00:00Z');
    expect(hasActiveSurge({ surge_multiplier: null, surge_expires_at: null }, now)).toBe(false);
    expect(hasActiveSurge({ surge_multiplier: 1.5, surge_expires_at: null }, now)).toBe(true);
    expect(hasActiveSurge({ surge_multiplier: 1.5, surge_expires_at: '2030-01-01T01:00:00Z' }, now)).toBe(true);
    expect(hasActiveSurge({ surge_multiplier: 1.5, surge_expires_at: '2029-12-31T23:00:00Z' }, now)).toBe(false);
    expect(hasActiveSurge({ surge_multiplier: 1.5, surge_expires_at: 'soon' }, now)).toBe(true);
    expect(hasActiveSurge({ surge_multiplier: 2, surge_expires_at: '2999-01-01T00:00:00Z' })).toBe(true);
  });
});
