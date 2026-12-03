import { RouAmountLike, rouAmount, rouAmountCode, rouAmountValue } from 'rou-shared-lib';
import { GeoZoneRequest } from '../shared/services/geo-zone.service';
import { DEFAULT_GEO_ZONE_TYPE, GEO_ZONE_PRIORITY_MAX, GEO_ZONE_PRIORITY_MIN, GEO_ZONE_TYPES } from './fare-engine.constants';

/** The service-area fields of a geo zone as the screen holds them (screen naming, like the rest of GeoZone). */
export interface GeoZoneAreaFields {
  city: string;
  zone_type: string;
  pickup_fee: number;
  drop_fee: number;
  /** Currency of the zone's amounts (from its fees or base override); '' when none names one. */
  currency: string;
  vehicle_types: string[];
  pickup_allowed: boolean;
  priority: number;
  queue_enabled: boolean;
  /** Active manual surge on the zone (Pricing stores it), null when none. */
  surge_multiplier: number | null;
  surge_expires_at: string | null;
}

/** What the zone form edits for those fields: the amounts as typed (number inputs may hand back numbers). */
export interface GeoZoneAreaDraft {
  city: string;
  zoneType: string;
  pickupFee: string | number;
  dropFee: string | number;
  vehicleTypes: string[];
  pickupAllowed: boolean;
  priority: string | number;
  queueEnabled: boolean;
}

function text(value: string | number | null | undefined): string {
  return value === null || value === undefined ? '' : String(value).trim();
}

/** A blank form: no city, type OTHER, no fees, every vehicle type, pickups allowed, priority 0, no queue. */
export function defaultZoneDraft(): GeoZoneAreaDraft {
  return { city: '', zoneType: DEFAULT_GEO_ZONE_TYPE, pickupFee: '', dropFee: '', vehicleTypes: [], pickupAllowed: true, priority: '0', queueEnabled: false };
}

function num(value: unknown, fallback: number): number {
  const n = Number(value);
  return value !== null && value !== undefined && value !== '' && Number.isFinite(n) ? n : fallback;
}

/** Vehicle types from an array or a comma list, upper-cased, without blanks. */
export function toVehicleTypes(value: unknown): string[] {
  const list = Array.isArray(value) ? value : typeof value === 'string' ? value.split(',') : [];
  return list.map((v) => String(v).trim().toUpperCase()).filter(Boolean);
}

/**
 * Reads the area fields from a zone in either API naming style; missing fields get the backend defaults. Fees arrive as
 * `{ code, value }` (or a legacy bare number) and are held as numbers with the zone's currency next to them.
 */
export function zoneAreaFieldsFromApi(zone: Record<string, unknown>): GeoZoneAreaFields {
  const pick = (camel: string, snake: string): unknown => zone[camel] ?? zone[snake];
  const allowed = pick('pickupAllowed', 'pickup_allowed');
  const queue = pick('queueEnabled', 'queue_enabled');
  const surge = pick('surgeMultiplier', 'surge_multiplier');
  const expires = pick('surgeExpiresAt', 'surge_expires_at');
  return {
    city: typeof zone['city'] === 'string' ? (zone['city'] as string) : '',
    zone_type: (pick('zoneType', 'zone_type') as string) || DEFAULT_GEO_ZONE_TYPE,
    pickup_fee: rouAmountValue(pick('pickupFee', 'pickup_fee') as RouAmountLike) ?? 0,
    drop_fee: rouAmountValue(pick('dropFee', 'drop_fee') as RouAmountLike) ?? 0,
    currency: [pick('pickupFee', 'pickup_fee'), pick('dropFee', 'drop_fee'), pick('baseFareOverride', 'base_fare_override')]
      .map((amount) => rouAmountCode(amount as RouAmountLike)).find((code) => !!code)
      ?? (typeof zone['currency'] === 'string' ? (zone['currency'] as string) : ''),
    vehicle_types: toVehicleTypes(pick('vehicleTypes', 'vehicle_types')),
    pickup_allowed: allowed === undefined || allowed === null ? true : allowed === true,
    priority: num(pick('priority', 'priority'), 0),
    queue_enabled: queue === true,
    surge_multiplier: surge === null || surge === undefined ? null : num(surge, 1),
    surge_expires_at: typeof expires === 'string' && expires ? expires : null,
  };
}

/** The form draft of a saved zone. */
export function zoneDraftOf(fields: GeoZoneAreaFields): GeoZoneAreaDraft {
  return {
    city: fields.city ?? '',
    zoneType: fields.zone_type || DEFAULT_GEO_ZONE_TYPE,
    pickupFee: fields.pickup_fee ? String(fields.pickup_fee) : '',
    dropFee: fields.drop_fee ? String(fields.drop_fee) : '',
    vehicleTypes: [...(fields.vehicle_types ?? [])],
    pickupAllowed: fields.pickup_allowed !== false,
    priority: String(fields.priority ?? 0),
    queueEnabled: fields.queue_enabled === true,
  };
}

/** Translation key of the draft's first problem, or '' when it can be saved. */
export function zoneDraftError(draft: GeoZoneAreaDraft): string {
  for (const fee of [text(draft.pickupFee), text(draft.dropFee)]) {
    if (fee && !(Number.isFinite(Number(fee)) && Number(fee) >= 0)) return 'adminFareEngine.zone.errors.fee';
  }
  const priority = Number(text(draft.priority));
  if (text(draft.priority) && !(Number.isInteger(priority) && priority >= GEO_ZONE_PRIORITY_MIN && priority <= GEO_ZONE_PRIORITY_MAX)) {
    return 'adminFareEngine.zone.errors.priority';
  }
  if (!GEO_ZONE_TYPES.includes(draft.zoneType)) return 'adminFareEngine.zone.errors.zoneType';
  return '';
}

/** The area part of a create/update body (call after {@link zoneDraftError} returned ''); fees go as `{ code, value }` in {@code currency}. */
export function zoneDraftToRequest(draft: GeoZoneAreaDraft, currency: string): Pick<
  GeoZoneRequest,
  'city' | 'zoneType' | 'pickupFee' | 'dropFee' | 'vehicleTypes' | 'pickupAllowed' | 'priority' | 'queueEnabled'
> {
  return {
    city: draft.city.trim(),
    zoneType: draft.zoneType,
    pickupFee: rouAmount(num(draft.pickupFee, 0), currency),
    dropFee: rouAmount(num(draft.dropFee, 0), currency),
    vehicleTypes: [...draft.vehicleTypes],
    pickupAllowed: draft.pickupAllowed,
    priority: Math.trunc(num(draft.priority, 0)),
    queueEnabled: draft.queueEnabled,
  };
}

/** True when the zone has a manual surge that has not expired at `now`. */
export function hasActiveSurge(fields: Pick<GeoZoneAreaFields, 'surge_multiplier' | 'surge_expires_at'>, now: number = Date.now()): boolean {
  if (fields.surge_multiplier === null || fields.surge_multiplier === undefined) return false;
  if (!fields.surge_expires_at) return true;
  const ends = new Date(fields.surge_expires_at).getTime();
  return Number.isNaN(ends) || ends > now;
}
