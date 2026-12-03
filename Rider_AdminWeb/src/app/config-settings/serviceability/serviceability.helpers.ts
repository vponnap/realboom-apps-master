import { MapPoint } from '../../shared/map/admin-map.models';
import { roundCoordinate } from '../../shared/map/geo-area.helpers';
import { CITY_SETTING_LABEL_KEYS, SETTING_ENUM_VALUE_LABEL_KEYS, SETTING_KEY_RADII_BY_VEHICLE, SETTING_KEY_SEARCH_RADII } from '../city-settings.constants';
import { formatSteps, formatVehicleSteps, parseStepsJson } from '../city-settings.helpers';
import { PricingEstimateRequest, ServiceabilitySetting } from './serviceability.models';

/** A value the service sent (string, number, boolean, array or object) as the text it would store. */
export function rawSettingText(value: unknown): string {
  if (value === null || value === undefined) return '';
  return typeof value === 'string' ? value : JSON.stringify(value);
}

/**
 * Display text of one effective setting. `t` translates a key. Radius steps read "2 → 4 → 6 km", booleans
 * Enabled/Disabled, known enum codes their label; anything else is shown as sent (API data is never translated).
 */
export function settingDisplayText(key: string, setting: ServiceabilitySetting, t: (key: string) => string): string {
  const raw = rawSettingText(setting.value);
  if (!raw) return t('adminShared.fields.none');
  if (key === SETTING_KEY_SEARCH_RADII) {
    const steps = parseStepsJson(raw);
    if (steps.length) return `${formatSteps(steps)} km`;
  }
  if (key === SETTING_KEY_RADII_BY_VEHICLE) {
    return formatVehicleSteps(raw) ?? t('adminConfigCities.dispatch.noVehicleSteps');
  }
  if (raw === 'true' || raw === 'false') return t(raw === 'true' ? 'adminConfigSettings.value.enabled' : 'adminConfigSettings.value.disabled');
  const enumKey = SETTING_ENUM_VALUE_LABEL_KEYS[key]?.[raw];
  return enumKey ? t(enumKey) : raw;
}

/** Keys in a stable order: the ones the screens name first (in their order), then the rest alphabetically. */
export function orderedSettingKeys(keys: readonly string[]): string[] {
  const known = Object.keys(CITY_SETTING_LABEL_KEYS);
  const rank = (k: string): number => {
    const i = known.indexOf(k);
    return i === -1 ? known.length : i;
  };
  return [...keys].sort((a, b) => rank(a) - rank(b) || a.localeCompare(b));
}

/** The estimate body for a trip from `pickup` (to `drop` when chosen), coordinates rounded to 6 decimals. */
export function buildEstimateRequest(
  pickup: MapPoint,
  drop: MapPoint | null,
  input: { vehicleType: string; distanceKm: number; durationMinutes: number },
  cityCode: string | null,
): PricingEstimateRequest {
  const request: PricingEstimateRequest = {
    pickupLat: roundCoordinate(pickup[0]),
    pickupLng: roundCoordinate(pickup[1]),
    distanceKm: Number(input.distanceKm),
    durationMinutes: Number(input.durationMinutes),
    vehicleType: input.vehicleType,
  };
  if (drop) {
    request.dropLat = roundCoordinate(drop[0]);
    request.dropLng = roundCoordinate(drop[1]);
  }
  if (cityCode) request.cityCode = cityCode;
  return request;
}
