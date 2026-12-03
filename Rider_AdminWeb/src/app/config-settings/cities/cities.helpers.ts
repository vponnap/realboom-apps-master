import { AbstractControl, ValidationErrors } from '@angular/forms';
import { MapPoint } from '../../shared/map/admin-map.models';
import { LatLngPair, isLatitude, isLongitude, roundPoint, toPolygon } from '../../shared/map/geo-area.helpers';
import {
  CITY_AREA_LABEL_KEYS,
  CITY_BOUNDARY_MAX_POINTS,
  CITY_BOUNDARY_MIN_POINTS,
  CITY_SERVICE_STATUSES,
  CITY_TIERS,
  DEFAULT_CITY_SERVICE_STATUS,
} from './cities.constants';
import { CityFormValue, CityServiceAreaFields, CityServiceStatus, CityTier, CityView } from './cities.models';

/** Form-group validator: the centre needs both latitude and longitude, or neither. */
export function centreTogetherValidator(group: AbstractControl): ValidationErrors | null {
  const lat = group.get('centerLat')?.value as number | null | undefined;
  const lng = group.get('centerLng')?.value as number | null | undefined;
  const hasLat = lat !== null && lat !== undefined;
  const hasLng = lng !== null && lng !== undefined;
  return hasLat === hasLng ? null : { centreIncomplete: true };
}

/** Translation key of the boundary's problem, or null when it is empty or has 3..500 points. */
export function boundaryErrorKey(points: readonly MapPoint[]): string | null {
  if (points.length === 0) return null;
  if (points.length < CITY_BOUNDARY_MIN_POINTS) return 'adminConfigCities.map.errors.tooFewPoints';
  if (points.length > CITY_BOUNDARY_MAX_POINTS) return 'adminConfigCities.map.errors.tooManyPoints';
  return null;
}

/** The city's saved boundary as points (the API may send an array or JSON text). */
export function boundaryOf(city: CityView | null | undefined): LatLngPair[] {
  return toPolygon(city?.boundary ?? null);
}

/** The city's centre, or null when it has none (or a broken one). */
export function centreOf(city: CityView | null | undefined): LatLngPair | null {
  const lat = city?.centerLat;
  const lng = city?.centerLng;
  return isLatitude(lat) && isLongitude(lng) ? [lat, lng] : null;
}

/** How the city's service area is set: a drawn boundary wins, then centre + radius, else none. */
export function areaKind(city: CityView): keyof typeof CITY_AREA_LABEL_KEYS {
  if (boundaryOf(city).length >= CITY_BOUNDARY_MIN_POINTS) return 'boundary';
  if (centreOf(city) && (city.serviceRadiusKm ?? 0) > 0) return 'circle';
  return 'none';
}

/** Known tier code, else null (an unknown or empty value is not sent). */
export function toTier(value: string | null | undefined): CityTier | null {
  return CITY_TIERS.find((t) => t === value) ?? null;
}

/** Known status code, else the backend default (LIVE). */
export function toServiceStatus(value: string | null | undefined): CityServiceStatus {
  return CITY_SERVICE_STATUSES.find((s) => s === value) ?? DEFAULT_CITY_SERVICE_STATUS;
}

/** Service-area part of a create/update body from the form and the drawn points (rounded to 6 decimals). */
export function serviceAreaPayload(form: CityFormValue, boundary: readonly MapPoint[]): CityServiceAreaFields {
  const num = (v: number | null): number | null => (v === null || v === undefined || Number.isNaN(v) ? null : Number(v));
  return {
    tier: toTier(form.tier),
    serviceStatus: toServiceStatus(form.serviceStatus),
    centerLat: num(form.centerLat),
    centerLng: num(form.centerLng),
    serviceRadiusKm: num(form.serviceRadiusKm),
    boundary: boundary.map((p) => roundPoint(p)),
    locationId: form.locationId?.trim() || null,
  };
}
