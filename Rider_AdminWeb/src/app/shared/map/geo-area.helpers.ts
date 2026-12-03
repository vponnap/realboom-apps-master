import { MapPoint } from './admin-map.models';
import { COORDINATE_DECIMALS, KM_PER_DEGREE_LATITUDE } from './area-map.constants';

/** A position as a mutable [latitude, longitude] pair (what the APIs send and receive). */
export type LatLngPair = [number, number];

/** True when `value` is a finite latitude in [-90, 90]. */
export function isLatitude(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value >= -90 && value <= 90;
}

/** True when `value` is a finite longitude in [-180, 180]. */
export function isLongitude(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value >= -180 && value <= 180;
}

/** Rounds a coordinate to the 6 decimals the backends store (about 10 cm). */
export function roundCoordinate(value: number): number {
  return Number(value.toFixed(COORDINATE_DECIMALS));
}

/** The point with both coordinates rounded. */
export function roundPoint(point: MapPoint): LatLngPair {
  return [roundCoordinate(point[0]), roundCoordinate(point[1])];
}

/**
 * Reads a polygon from what an API returned: an array of [lat, lng] pairs, or the same as JSON text. Pairs that are
 * not two finite numbers in range are dropped; anything unreadable gives an empty list.
 */
export function toPolygon(value: unknown): LatLngPair[] {
  let source: unknown = value;
  if (typeof value === 'string') {
    if (!value.trim()) return [];
    try {
      source = JSON.parse(value);
    } catch {
      return [];
    }
  }
  if (!Array.isArray(source)) return [];
  return source
    .filter((p): p is unknown[] => Array.isArray(p) && p.length >= 2)
    .map((p) => [Number(p[0]), Number(p[1])] as LatLngPair)
    .filter(([lat, lng]) => isLatitude(lat) && isLongitude(lng));
}

/** Average of the points (good enough as a label position or a suggested centre); null for no points. */
export function polygonCentroid(points: readonly MapPoint[]): LatLngPair | null {
  if (!points.length) return null;
  const sum = points.reduce((acc, p) => [acc[0] + p[0], acc[1] + p[1]], [0, 0]);
  return roundPoint([sum[0] / points.length, sum[1] / points.length]);
}

/** Four corners of the box around a circle, so a map can be fitted to it. */
export function circleBoxPoints(center: MapPoint, radiusKm: number): LatLngPair[] {
  const dLat = radiusKm / KM_PER_DEGREE_LATITUDE;
  const cos = Math.cos((center[0] * Math.PI) / 180);
  const dLng = radiusKm / (KM_PER_DEGREE_LATITUDE * (Math.abs(cos) < 1e-6 ? 1e-6 : Math.abs(cos)));
  return [
    [center[0] + dLat, center[1] - dLng],
    [center[0] + dLat, center[1] + dLng],
    [center[0] - dLat, center[1] + dLng],
    [center[0] - dLat, center[1] - dLng],
  ];
}
