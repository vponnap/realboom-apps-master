import type { RouStatTone } from 'rou-shared-lib';
import type { MapMarkerStyle, MapPoint, MapShapeStyle } from '../shared/map/admin-map.models';
import type { FareEngineTabConfig } from './fare-engine';
import type { FareVehicleOption } from './fare-vehicle-types.helpers';

/**
 * The built-in vehicle types: shown while the Config catalogue loads or cannot be read, and the source of the translated
 * label of these codes. `value` is sent to the backend; `labelKey` is display only.
 */
export const VEHICLE_TYPES: readonly FareVehicleOption[] = [
  { value: 'BIKE', labelKey: 'fleet.vehicleTypes.bike' },
  { value: 'AUTO', labelKey: 'fleet.vehicleTypes.auto' },
  { value: 'CAB_ECONOMY', labelKey: 'fleet.vehicleTypes.cabEconomy' },
  { value: 'CAB_PREMIUM', labelKey: 'fleet.vehicleTypes.cabPremium' },
  { value: 'BATTERY_CAB', labelKey: 'fleet.vehicleTypes.batteryCab' },
];

/** Translation key of each built-in vehicle type, by code. */
export const VEHICLE_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = Object.fromEntries(
  VEHICLE_TYPES.map((type) => [type.value, type.labelKey ?? type.value]),
);

/** `id` is an internal identifier (compared in code); `labelKey` is the translated tab caption. */
export const FARE_ENGINE_TABS: FareEngineTabConfig[] = [
  { id: 'Base Rates', labelKey: 'fareEngine.tabs.baseRates', icon: 'bi-table' },
  { id: 'Surge Settings', labelKey: 'fareEngine.tabs.surgeSettings', icon: 'bi-lightning' },
  { id: 'Night Charges', labelKey: 'fareEngine.tabs.nightCharges', icon: 'bi-moon-stars' },
  { id: 'Geo-Zones', labelKey: 'fareEngine.tabs.geoZones', icon: 'bi-map' },
  { id: 'Calculator', labelKey: 'fareEngine.tabs.calculator', icon: 'bi-calculator' },
  { id: 'Surge History', labelKey: 'fareEngine.tabs.surgeHistory', icon: 'bi-graph-up' },
];

/** Column definition: `key` is the row field (dot path), `labelKey` the translated heading. */
export interface FareEngineColumnDef {
  key: string;
  labelKey: string;
}

/** Surge history table (paginated, server side). */
export const FARE_SURGE_HISTORY_COLUMNS: readonly FareEngineColumnDef[] = [
  { key: 'zone', labelKey: 'fareEngine.surgeHistory.table.zone' },
  { key: 'surge_multiplier', labelKey: 'fareEngine.surgeHistory.table.surgeMultiplier' },
  { key: 'ratio', labelKey: 'fareEngine.surgeHistory.table.ratio' },
  { key: 'created_at', labelKey: 'fareEngine.surgeHistory.table.recordedAt' },
];

/** Live surge hot-zones list (top 10 zones currently above 1.0x). */
export const FARE_LIVE_SURGE_COLUMNS: readonly FareEngineColumnDef[] = [
  { key: 'zone', labelKey: 'fareEngine.surgeHistory.table.zone' },
  { key: 'surge', labelKey: 'fareEngine.surgeHistory.table.surgeMultiplier' },
];

export type FareEngineStatId = 'configuredClasses' | 'avgBaseFare' | 'activeGeoZones' | 'liveSurgeZones';

export interface FareEngineStatTile {
  id: FareEngineStatId;
  labelKey: string;
  icon: string;
  tone: RouStatTone;
}

/** Headline tiles above the tab switcher; values are computed in the component. */
export const FARE_ENGINE_STAT_TILES: readonly FareEngineStatTile[] = [
  { id: 'configuredClasses', labelKey: 'fareEngine.summary.configuredClasses', icon: 'bi-car-front', tone: 'blue' },
  { id: 'avgBaseFare', labelKey: 'fareEngine.summary.avgBaseFare', icon: 'bi-currency-rupee', tone: 'green' },
  { id: 'activeGeoZones', labelKey: 'fareEngine.summary.activeGeoZones', icon: 'bi-map', tone: 'orange' },
  { id: 'liveSurgeZones', labelKey: 'fareEngine.summary.liveSurgeZones', icon: 'bi-lightning-charge', tone: 'purple' },
];

/** Surge history page size (the API returns pages of this size; no selector is shown). */
export const FARE_SURGE_HISTORY_PAGE_SIZE = 15;

/** Geo-zone map: first view (Hyderabad), fitting the view to zones, and how zones and the zone being drawn look. */
export const GEO_MAP_DEFAULT_CENTER: MapPoint = [17.385, 78.4867];
export const GEO_MAP_DEFAULT_ZOOM = 11;
export const GEO_MAP_FIT_PADDING = 54;
export const GEO_MAP_FIT_MAX_ZOOM = 15;
export const GEO_MAP_INITIAL_FIT_PADDING = 42;
export const GEO_MAP_INITIAL_FIT_MAX_ZOOM = 14;
/** The map is told to re-measure itself this long after it is created (its tab has just been shown). */
export const GEO_MAP_RESIZE_DELAY_MS = 80;

export const GEO_ZONE_ACTIVE_COLOR = '#0B6E4F';
export const GEO_ZONE_INACTIVE_COLOR = '#94a3b8';
export const GEO_ZONE_CENTER_ACTIVE_COLOR = '#d4a017';
export const GEO_ZONE_WEIGHT = 2;
export const GEO_ZONE_SELECTED_WEIGHT = 3;
export const GEO_ZONE_ACTIVE_FILL_OPACITY = 0.18;
export const GEO_ZONE_INACTIVE_FILL_OPACITY = 0.08;
export const GEO_ZONE_CENTER_MARKER_STYLE: MapMarkerStyle = { radius: 5, color: '#fff', weight: 2, fillOpacity: 1 };

/** The zone being drawn: numbered orange points and a dashed outline once there are three. */
export const DRAFT_POINT_LABEL_CLASS = 'draft-point-label';
export const DRAFT_POINT_MARKER_STYLE: MapMarkerStyle = { radius: 4, color: '#fff', weight: 2, fillColor: '#f97316', fillOpacity: 1 };
export const DRAFT_POLYGON_STYLE: MapShapeStyle = { color: '#f97316', weight: 2, dashArray: '6 6', fillColor: '#f97316', fillOpacity: 0.12 };

/** Kinds of Pricing geo-zone (backend codes, sent untranslated). New zones are OTHER, like the backend default. */
export const GEO_ZONE_TYPES: readonly string[] = ['AIRPORT', 'RAILWAY_STATION', 'BUS_STAND', 'MALL', 'HIGH_DEMAND', 'RESTRICTED', 'OTHER'];
export const DEFAULT_GEO_ZONE_TYPE = 'OTHER';
/** Translated labels of the zone types (unknown codes are shown raw). */
export const ZONE_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  AIRPORT: 'adminFareEngine.zoneTypes.AIRPORT',
  RAILWAY_STATION: 'adminFareEngine.zoneTypes.RAILWAY_STATION',
  BUS_STAND: 'adminFareEngine.zoneTypes.BUS_STAND',
  MALL: 'adminFareEngine.zoneTypes.MALL',
  HIGH_DEMAND: 'adminFareEngine.zoneTypes.HIGH_DEMAND',
  RESTRICTED: 'adminFareEngine.zoneTypes.RESTRICTED',
  OTHER: 'adminFareEngine.zoneTypes.OTHER',
};
/** Zone priority bounds (higher wins where zones overlap). */
export const GEO_ZONE_PRIORITY_MIN = 0;
export const GEO_ZONE_PRIORITY_MAX = 1000;
/** Rate-card city value meaning "the organisation's default card" (no city). */
export const ORG_DEFAULT_RATE_CARD_CITY = '';
