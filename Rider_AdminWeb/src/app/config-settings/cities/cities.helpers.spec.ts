import { FormControl, FormGroup } from '@angular/forms';
import { partial } from '../../../testing/component-test.helpers';
import { areaKind, boundaryErrorKey, boundaryOf, centreOf, centreTogetherValidator, serviceAreaPayload, toServiceStatus, toTier } from './cities.helpers';
import { CityFormValue, CityView } from './cities.models';

const city = (over: Partial<CityView>): CityView => partial<CityView>({ code: 'HYD', name: 'Hyderabad', ...over });
const SQUARE = [[1, 1], [1, 2], [2, 2]];

describe('cities helpers', () => {
  it('requires the centre latitude and longitude together', () => {
    const group = (lat: number | null, lng: number | null) =>
      new FormGroup({ centerLat: new FormControl(lat), centerLng: new FormControl(lng) });
    expect(centreTogetherValidator(group(null, null))).toBeNull();
    expect(centreTogetherValidator(group(1, 2))).toBeNull();
    expect(centreTogetherValidator(group(1, null))).toEqual({ centreIncomplete: true });
    expect(centreTogetherValidator(group(null, 2))).toEqual({ centreIncomplete: true });
  });

  it('checks the boundary size (empty is allowed)', () => {
    expect(boundaryErrorKey([])).toBeNull();
    expect(boundaryErrorKey([[1, 1], [2, 2]])).toBe('adminConfigCities.map.errors.tooFewPoints');
    expect(boundaryErrorKey(SQUARE as [number, number][])).toBeNull();
    expect(boundaryErrorKey(Array.from({ length: 501 }, (_, i) => [i / 1000, 1] as [number, number]))).toBe('adminConfigCities.map.errors.tooManyPoints');
  });

  it('reads the boundary, the centre and the kind of area', () => {
    expect(boundaryOf(city({ boundary: JSON.stringify(SQUARE) }))).toEqual(SQUARE);
    expect(boundaryOf(null)).toEqual([]);
    expect(centreOf(city({ centerLat: 17, centerLng: 78 }))).toEqual([17, 78]);
    expect(centreOf(city({ centerLat: 17, centerLng: null }))).toBeNull();
    expect(centreOf(undefined)).toBeNull();
    expect(areaKind(city({ boundary: SQUARE }))).toBe('boundary');
    expect(areaKind(city({ centerLat: 17, centerLng: 78, serviceRadiusKm: 10 }))).toBe('circle');
    expect(areaKind(city({ centerLat: 17, centerLng: 78, serviceRadiusKm: 0 }))).toBe('none');
    expect(areaKind(city({}))).toBe('none');
  });

  it('narrows tier and status codes', () => {
    expect(toTier('METRO')).toBe('METRO');
    expect(toTier('')).toBeNull();
    expect(toTier('MEGA')).toBeNull();
    expect(toServiceStatus('PAUSED')).toBe('PAUSED');
    expect(toServiceStatus('???')).toBe('LIVE');
    expect(toServiceStatus(null)).toBe('LIVE');
  });

  it('builds the service-area payload with rounded points', () => {
    const form: CityFormValue = {
      code: 'HYD', name: 'H', timezone: 'Asia/Kolkata', tier: 'TIER_2', serviceStatus: 'COMING_SOON',
      centerLat: 17.1, centerLng: 78.2, serviceRadiusKm: 15, locationId: ' loc-1 ',
    };
    expect(serviceAreaPayload(form, [[1.12345678, 2], [3, 4], [5, 6]])).toEqual({
      tier: 'TIER_2', serviceStatus: 'COMING_SOON', centerLat: 17.1, centerLng: 78.2, serviceRadiusKm: 15,
      boundary: [[1.123457, 2], [3, 4], [5, 6]], locationId: 'loc-1',
    });
    const blank = serviceAreaPayload({ ...form, tier: '', serviceStatus: '', centerLat: null, centerLng: Number.NaN, serviceRadiusKm: null, locationId: '' }, []);
    expect(blank).toEqual({ tier: null, serviceStatus: 'LIVE', centerLat: null, centerLng: null, serviceRadiusKm: null, boundary: [], locationId: null });
  });
});
