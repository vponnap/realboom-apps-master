import {
  EARTH_RADIUS_M,
  GOOGLE_MAPS_DIRECTIONS_URL,
  RIDE_DISPUTE_METRES_LIMIT,
  RIDE_DISPUTE_NO_VALUE,
  RIDE_DISPUTE_TIMELINE,
} from './ride-disputes.constants';
import { ROU_AMOUNT_FALLBACK_CURRENCY, RouAmount, RouAmountLike, rouAmountCode, rouAmountValue, rouMoneyText } from 'rou-shared-lib';
import { PageView } from '../shared/models/api-envelopes.models';
import { DisputeTimelineStep, DisputedRide, DisputedRidePage, LatLng } from './ride-disputes.models';

/** A coordinate pair when both numbers are present and finite, else null. */
export function point(lat: number | null | undefined, lng: number | null | undefined): LatLng | null {
  return typeof lat === 'number' && typeof lng === 'number' && Number.isFinite(lat) && Number.isFinite(lng) ? { lat, lng } : null;
}

/** Straight-line (haversine) distance in metres between two points. */
export function distanceMetres(a: LatLng, b: LatLng): number {
  const rad = (deg: number): number => (deg * Math.PI) / 180;
  const dLat = rad(b.lat - a.lat);
  const dLng = rad(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(h)));
}

/** How far the trip really ended from the booked drop, in metres, or null when either point is unknown. */
export function dropGapMetres(ride: DisputedRide): number | null {
  const booked = point(ride.dropLat, ride.dropLng);
  const actual = point(ride.actualDropLat, ride.actualDropLng);
  return booked && actual ? distanceMetres(booked, actual) : null;
}

/** "850 m" below a kilometre, "2.35 km" above; the em dash when unknown. */
export function formatDistance(metres: number | null): string {
  if (metres === null) return RIDE_DISPUTE_NO_VALUE;
  return metres < RIDE_DISPUTE_METRES_LIMIT ? `${Math.round(metres)} m` : `${(metres / 1000).toFixed(2)} km`;
}

/**
 * An amount with its currency's symbol and decimals ({ code, value }, or a legacy bare number in INR); the em dash when unknown.
 */
export function formatFare(amount: RouAmountLike, locale = 'en-IN'): string {
  const value = rouAmountValue(amount);
  return value === null ? RIDE_DISPUTE_NO_VALUE : rouMoneyText(value, rouAmountCode(amount, ROU_AMOUNT_FALLBACK_CURRENCY), locale);
}

/**
 * Google Maps directions from the booked drop to where the trip ended (or a single pin when only one is known).
 * The numbers come from the ride, never from user input. Null when neither point is known.
 */
export function dropMapUrl(ride: DisputedRide): string | null {
  const booked = point(ride.dropLat, ride.dropLng);
  const actual = point(ride.actualDropLat, ride.actualDropLng);
  const coords = (p: LatLng): string => `${p.lat},${p.lng}`;
  if (booked && actual) {
    return `${GOOGLE_MAPS_DIRECTIONS_URL}&origin=${coords(booked)}&destination=${coords(actual)}`;
  }
  const only = booked ?? actual;
  return only ? `${GOOGLE_MAPS_DIRECTIONS_URL}&destination=${coords(only)}` : null;
}

/** The timeline steps that have a time, in ride order. */
export function timelineSteps(ride: DisputedRide): DisputeTimelineStep[] {
  return RIDE_DISPUTE_TIMELINE.flatMap(({ field, labelKey }) => {
    const at = ride[field];
    return typeof at === 'string' && at ? [{ labelKey, at }] : [];
  });
}

/** The fare a ride is charged at: final when set, else estimated. */
export function chargedFare(ride: DisputedRide): RouAmount | null {
  return rouAmountValue(ride.finalFare) !== null ? ride.finalFare : rouAmountValue(ride.estimatedFare) !== null ? ride.estimatedFare : null;
}

/** The currency of a ride's amounts (an adjusted fare is sent in it); INR for a ride whose amounts name none. */
export function disputeCurrency(ride: DisputedRide): string {
  return rouAmountCode(ride.finalFare ?? ride.estimatedFare ?? ride.waitingCharge, ROU_AMOUNT_FALLBACK_CURRENCY);
}

/** AdminAPI's zero-based page as the one-based PageView the table footer uses; a missing or odd body is an empty page. */
export function toDisputePageView(raw: DisputedRidePage | null | undefined, page: number, pageSize: number): PageView<DisputedRide> {
  const items = Array.isArray(raw?.content) ? raw.content : [];
  const total = typeof raw?.totalElements === 'number' ? raw.totalElements : items.length;
  const size = typeof raw?.size === 'number' && raw.size > 0 ? raw.size : pageSize;
  const totalPages = typeof raw?.totalPages === 'number' ? raw.totalPages : Math.max(1, Math.ceil(total / Math.max(size, 1)));
  return { items, total, page: typeof raw?.page === 'number' ? raw.page + 1 : page, pageSize: size, totalPages };
}
