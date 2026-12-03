import { RouStatTone } from 'rou-shared-lib';
import { CityServiceStatus, CityTier } from './cities.models';
import { StatusTone } from '../../shared/ui/ui.constants';

/** Mirrors CityRequests / SettingConstants.CITY_CODE in Rider_ConfigService. */
export const CITY_CODE_PATTERN = /^[A-Z0-9_-]{2,20}$/;
export const CITY_CODE_MIN = 2;
export const CITY_CODE_MAX = 20;
export const CITY_NAME_MAX = 100;
export const CITY_TIMEZONE_MAX = 60;
export const DEFAULT_CITY_TIMEZONE = 'Asia/Kolkata';

/** Offered when the browser cannot enumerate IANA zones (`Intl.supportedValuesOf`). */
export const FALLBACK_TIMEZONES: readonly string[] = [
  'Asia/Kolkata',
  'Asia/Dhaka',
  'Asia/Dubai',
  'Asia/Karachi',
  'Asia/Colombo',
  'Asia/Kathmandu',
  'Asia/Singapore',
  'Europe/London',
  'UTC',
];

export const CITY_ACTIVE_TONES: Readonly<Record<'true' | 'false', StatusTone>> = { true: 'success', false: 'neutral' };

export const CITY_ACTIVE_LABEL_KEYS: Readonly<Record<'true' | 'false', string>> = {
  true: 'adminConfigContent.active',
  false: 'adminConfigContent.inactive',
};

/** Columns of the city list (`rou-common-table`); `name` also carries the code, `updatedAt` the editor. */
export const CITY_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'name', labelKey: 'adminConfigCities.name' },
  { key: 'tier', labelKey: 'adminConfigCities.tier' },
  { key: 'serviceStatus', labelKey: 'adminConfigCities.serviceStatus' },
  { key: 'serviceArea', labelKey: 'adminConfigCities.serviceArea' },
  { key: 'timezone', labelKey: 'adminConfigCities.timezone' },
  { key: 'active', labelKey: 'adminConfigCities.active' },
  { key: 'updatedAt', labelKey: 'adminConfigCities.updatedAt' },
];

/** Headline tiles above the city list (`rou-stat-cards`). */
export type CityStatField = 'total' | 'active' | 'inactive';
export const CITY_STAT_TILES: readonly { field: CityStatField; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'total', labelKey: 'adminConfigCities.statTotal', icon: 'bi-buildings-fill', tone: 'blue' },
  { field: 'active', labelKey: 'adminConfigContent.active', icon: 'bi-check-circle-fill', tone: 'green' },
  { field: 'inactive', labelKey: 'adminConfigContent.inactive', icon: 'bi-pause-circle-fill', tone: 'orange' },
];

/** Tiers a city can have (backend codes, sent untranslated). */
export const CITY_TIERS: readonly CityTier[] = ['METRO', 'TIER_2', 'TIER_3', 'TOWN'];
export const CITY_TIER_LABEL_KEYS: Readonly<Record<string, string>> = {
  METRO: 'adminConfigCities.tiers.METRO',
  TIER_2: 'adminConfigCities.tiers.TIER_2',
  TIER_3: 'adminConfigCities.tiers.TIER_3',
  TOWN: 'adminConfigCities.tiers.TOWN',
};

/** Booking states of a city (backend codes, sent untranslated). New cities start LIVE, like the backend default. */
export const CITY_SERVICE_STATUSES: readonly CityServiceStatus[] = ['LIVE', 'PAUSED', 'COMING_SOON'];
export const DEFAULT_CITY_SERVICE_STATUS: CityServiceStatus = 'LIVE';
export const CITY_SERVICE_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  LIVE: 'adminConfigCities.serviceStatuses.LIVE',
  PAUSED: 'adminConfigCities.serviceStatuses.PAUSED',
  COMING_SOON: 'adminConfigCities.serviceStatuses.COMING_SOON',
};
export const CITY_SERVICE_STATUS_TONES: Readonly<Record<string, StatusTone>> = { LIVE: 'success', PAUSED: 'warning', COMING_SOON: 'info' };

/** Limits of the service-area fields; mirror the backend's CreateCityRequest / UpdateCityRequest validation. */
export const CITY_RADIUS_MIN_KM = 0.5;
export const CITY_RADIUS_MAX_KM = 200;
export const CITY_BOUNDARY_MIN_POINTS = 3;
export const CITY_BOUNDARY_MAX_POINTS = 500;
export const CITY_LOCATION_ID_MAX = 64;
export const CITY_LAT_MIN = -90;
export const CITY_LAT_MAX = 90;
export const CITY_LNG_MIN = -180;
export const CITY_LNG_MAX = 180;
/** Map height of the city editor, in pixels. */
export const CITY_MAP_HEIGHT_PX = 380;

/** Translation key of the "service area" list cell for each way a city's area can be set. */
export const CITY_AREA_LABEL_KEYS = {
  boundary: 'adminConfigCities.area.boundary',
  circle: 'adminConfigCities.area.circle',
  none: 'adminConfigCities.area.none',
} as const;
