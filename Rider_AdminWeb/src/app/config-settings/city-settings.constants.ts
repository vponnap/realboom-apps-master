import { StatusTone } from '../shared/ui/ui.constants';
import { CitySettingDef, CitySettingGroup } from './city-settings.models';

/** Radius-step rules, as Rider_ConfigService validates `dispatch.searchRadiiKm` (and each vehicle type's steps). */
export const RADIUS_STEP_MIN_KM = 0.5;
export const RADIUS_STEP_MAX_KM = 50;
export const RADIUS_STEPS_MIN_COUNT = 1;
export const RADIUS_STEPS_MAX_COUNT = 6;

/** Setting keys with a special editor or meaning on the city screens (catalogue keys: never translated or renamed). */
export const SETTING_KEY_SEARCH_RADII = 'dispatch.searchRadiiKm';
export const SETTING_KEY_RADII_BY_VEHICLE = 'dispatch.searchRadiiKmByVehicleType';
export const SETTING_KEY_MAX_PICKUP_KM = 'dispatch.maxPickupDistanceKm';
export const SETTING_KEY_DROP_OUTSIDE_AREA = 'ride.dropOutsideArea';

/** The settings the Dispatch & radius tab edits per city (section 7.3 of the city service-area design, plus the radius steps). */
export const CITY_DISPATCH_SETTINGS: readonly CitySettingDef[] = [
  { key: SETTING_KEY_SEARCH_RADII, group: 'dispatch', editor: 'steps' },
  { key: SETTING_KEY_RADII_BY_VEHICLE, group: 'dispatch', editor: 'vehicleSteps' },
  { key: SETTING_KEY_MAX_PICKUP_KM, group: 'dispatch', editor: 'value' },
  { key: 'dispatch.restrictToCityDrivers', group: 'dispatch', editor: 'value' },
  { key: 'dispatch.maxPickupEtaMinutes', group: 'dispatch', editor: 'value' },
  { key: 'dispatch.avgPickupSpeedKmph', group: 'dispatch', editor: 'value' },
  { key: 'dispatch.airportQueue.enabled', group: 'dispatch', editor: 'value' },
  { key: 'geo.nearbyDisplayRadiusKm', group: 'location', editor: 'value' },
  { key: 'ride.serviceability.enforce', group: 'ride', editor: 'value' },
  { key: SETTING_KEY_DROP_OUTSIDE_AREA, group: 'ride', editor: 'value' },
  { key: 'pricing.zones.enabled', group: 'pricing', editor: 'value' },
  { key: 'pricing.outsideArea.perKmFee', group: 'pricing', editor: 'value' },
  { key: 'pricing.longPickup.freeKm', group: 'pricing', editor: 'value' },
  { key: 'pricing.longPickup.perKmFee', group: 'pricing', editor: 'value' },
  { key: 'pricing.longPickup.maxFee', group: 'pricing', editor: 'value' },
];

export const CITY_SETTING_GROUPS: readonly CitySettingGroup[] = ['dispatch', 'location', 'ride', 'pricing'];
export const CITY_SETTING_GROUP_LABEL_KEYS: Readonly<Record<CitySettingGroup, string>> = {
  dispatch: 'adminConfigCities.dispatch.groups.dispatch',
  location: 'adminConfigCities.dispatch.groups.location',
  ride: 'adminConfigCities.dispatch.groups.ride',
  pricing: 'adminConfigCities.dispatch.groups.pricing',
};

/**
 * Readable names of the settings shown on the city screens, by catalogue key. Keys not listed fall back to a name
 * made from the key itself (humanizeKey).
 */
export const CITY_SETTING_LABEL_KEYS: Readonly<Record<string, string>> = {
  'dispatch.searchRadiiKm': 'adminConfigCities.settings.searchRadiiKm',
  'dispatch.searchRadiiKmByVehicleType': 'adminConfigCities.settings.searchRadiiKmByVehicleType',
  'dispatch.maxPickupDistanceKm': 'adminConfigCities.settings.maxPickupDistanceKm',
  'dispatch.restrictToCityDrivers': 'adminConfigCities.settings.restrictToCityDrivers',
  'dispatch.maxPickupEtaMinutes': 'adminConfigCities.settings.maxPickupEtaMinutes',
  'dispatch.avgPickupSpeedKmph': 'adminConfigCities.settings.avgPickupSpeedKmph',
  'dispatch.airportQueue.enabled': 'adminConfigCities.settings.airportQueueEnabled',
  'geo.nearbyDisplayRadiusKm': 'adminConfigCities.settings.nearbyDisplayRadiusKm',
  'ride.serviceability.enforce': 'adminConfigCities.settings.serviceabilityEnforce',
  'ride.dropOutsideArea': 'adminConfigCities.settings.dropOutsideArea',
  'pricing.zones.enabled': 'adminConfigCities.settings.zonesEnabled',
  'pricing.outsideArea.perKmFee': 'adminConfigCities.settings.outsideAreaPerKmFee',
  'pricing.longPickup.freeKm': 'adminConfigCities.settings.longPickupFreeKm',
  'pricing.longPickup.perKmFee': 'adminConfigCities.settings.longPickupPerKmFee',
  'pricing.longPickup.maxFee': 'adminConfigCities.settings.longPickupMaxFee',
  'pricing.nightStart': 'adminConfigCities.settings.nightStart',
  'pricing.nightEnd': 'adminConfigCities.settings.nightEnd',
  'ride.cancellation.driverArrivingFee': 'adminConfigCities.settings.driverArrivingFee',
};

/** Translated labels of ENUM setting values, by setting key then value code (unknown codes are shown raw). */
export const SETTING_ENUM_VALUE_LABEL_KEYS: Readonly<Record<string, Readonly<Record<string, string>>>> = {
  [SETTING_KEY_DROP_OUTSIDE_AREA]: {
    ALLOW: 'adminConfigCities.dropOutsideArea.ALLOW',
    ALLOW_WITH_FEE: 'adminConfigCities.dropOutsideArea.ALLOW_WITH_FEE',
    BLOCK: 'adminConfigCities.dropOutsideArea.BLOCK',
  },
};

export const SETTING_SOURCE_LABEL_KEYS: Readonly<Record<string, string>> = {
  CITY: 'adminConfigCities.source.CITY',
  GLOBAL: 'adminConfigCities.source.GLOBAL',
  DEFAULT: 'adminConfigCities.source.DEFAULT',
};
export const SETTING_SOURCE_TONES: Readonly<Record<string, StatusTone>> = { CITY: 'info', GLOBAL: 'neutral', DEFAULT: 'neutral' };

/**
 * Suggested radius steps and maximum pickup distance by city tier (starting values of the design, section 3.3). Offered
 * as a one-click fill in the editor; nothing is saved until the admin saves.
 */
export const TIER_RADIUS_SUGGESTIONS: Readonly<Record<string, { steps: readonly number[]; maxPickupKm: number }>> = {
  METRO: { steps: [2, 4, 6], maxPickupKm: 8 },
  TIER_2: { steps: [3, 5, 8], maxPickupKm: 10 },
  TIER_3: { steps: [3, 6, 10], maxPickupKm: 12 },
  TOWN: { steps: [5, 10, 15], maxPickupKm: 15 },
};

/** Separator of radius steps when shown as text ("2 → 4 → 6"). */
export const RADIUS_STEPS_SEPARATOR = ' → ';
