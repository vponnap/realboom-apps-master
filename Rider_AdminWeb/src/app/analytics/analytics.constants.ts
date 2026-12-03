import type { RouStatTone } from 'rou-shared-lib';
import type { MapPoint } from '../shared/map/admin-map.models';
import type { AnalyticsTab } from './analytics';

/** Column definition: `key` is the row field (dot path), `labelKey` the translated heading. */
export interface AnalyticsColumnDef {
  key: string;
  labelKey: string;
}

/** Stat tile definition: `id` names the field of the loaded data the value is read from. */
export interface AnalyticsStatTile<K extends string = string> {
  id: K;
  labelKey: string;
  icon: string;
  tone: RouStatTone;
}

export const REVENUE_TREND_COLUMNS: readonly AnalyticsColumnDef[] = [
  { key: 'period', labelKey: 'adminAnalytics.common.period' },
  { key: 'gross_revenue', labelKey: 'adminAnalytics.revenue.grossRevenue' },
  { key: 'net_revenue', labelKey: 'adminAnalytics.revenue.netPayouts' },
];

export const DRIVER_LEADERBOARD_COLUMNS: readonly AnalyticsColumnDef[] = [
  { key: 'rank', labelKey: 'adminAnalytics.drivers.colRank' },
  { key: 'name', labelKey: 'adminAnalytics.drivers.colName' },
  { key: 'city', labelKey: 'adminAnalytics.drivers.colCity' },
  { key: 'total_rides', labelKey: 'adminAnalytics.drivers.colRidesTaken' },
  { key: 'avg_rating', labelKey: 'adminAnalytics.drivers.colAvgRating' },
  { key: 'acceptance_rate', labelKey: 'adminAnalytics.drivers.colAcceptanceRate' },
];

export const ZONE_DEMAND_COLUMNS: readonly AnalyticsColumnDef[] = [
  { key: 'zone_name', labelKey: 'adminAnalytics.zones.colZone' },
  { key: 'ride_count', labelKey: 'adminAnalytics.zones.colRides' },
  { key: 'intensity', labelKey: 'adminAnalytics.zones.colIntensity' },
  { key: 'latLng', labelKey: 'adminAnalytics.zones.colLatLng' },
];

export const CUSTOMER_TREND_COLUMNS: readonly AnalyticsColumnDef[] = [
  { key: 'period', labelKey: 'adminAnalytics.common.period' },
  { key: 'returning', labelKey: 'adminAnalytics.customers.colReturning' },
  { key: 'new', labelKey: 'adminAnalytics.customers.colNew' },
  { key: 'total', labelKey: 'adminAnalytics.customers.colTotal' },
];

export type RidesStatId = 'total_rides' | 'completed' | 'avg_fare';
export type CustomersStatId = 'dau' | 'mau' | 'retention_rate' | 'avg_ltv';

export const RIDES_STAT_TILES: readonly AnalyticsStatTile<RidesStatId>[] = [
  { id: 'total_rides', labelKey: 'adminAnalytics.rides.totalRides', icon: 'bi-car-front', tone: 'blue' },
  { id: 'completed', labelKey: 'adminAnalytics.rides.completedRides', icon: 'bi-check-circle', tone: 'green' },
  { id: 'avg_fare', labelKey: 'adminAnalytics.rides.avgFare', icon: 'bi-wallet2', tone: 'purple' },
];

export const CUSTOMERS_STAT_TILES: readonly AnalyticsStatTile<CustomersStatId>[] = [
  { id: 'dau', labelKey: 'adminAnalytics.customers.dau', icon: 'bi-person', tone: 'blue' },
  { id: 'mau', labelKey: 'adminAnalytics.customers.mau', icon: 'bi-people', tone: 'green' },
  { id: 'retention_rate', labelKey: 'adminAnalytics.customers.retention', icon: 'bi-graph-up-arrow', tone: 'purple' },
  { id: 'avg_ltv', labelKey: 'adminAnalytics.customers.avgLtv', icon: 'bi-wallet2', tone: 'orange' },
];

/** Tab definitions; `labelKey` is a translation key (adminAnalytics.tabs.*). */
export const ANALYTICS_TABS: AnalyticsTab[] = [
  { id: 'revenue', labelKey: 'adminAnalytics.tabs.revenue', icon: 'bi-wallet2' },
  { id: 'rides', labelKey: 'adminAnalytics.tabs.rides', icon: 'bi-car-front' },
  { id: 'drivers', labelKey: 'adminAnalytics.tabs.drivers', icon: 'bi-person-badge' },
  { id: 'vendors', labelKey: 'adminAnalytics.tabs.vendors', icon: 'bi-shield-check' },
  { id: 'zones', labelKey: 'adminAnalytics.tabs.zones', icon: 'bi-map' },
  { id: 'customers', labelKey: 'adminAnalytics.tabs.customers', icon: 'bi-people' },
];

/** Day identifiers for the peak-hours heatmap (index 0 = Monday); resolved via adminAnalytics.days.*. */
export const HEATMAP_DAY_KEYS: string[] = ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun'];

/** Maps platform-summary API keys to translation keys; unknown keys fall back to a humanised label. */
export const PLATFORM_SUMMARY_LABEL_KEYS: Record<string, string> = {
  totalRides: 'adminAnalytics.summary.labels.totalRides',
  completedRides: 'adminAnalytics.summary.labels.completedRides',
  totalDrivers: 'adminAnalytics.summary.labels.totalDrivers',
  activeDrivers: 'adminAnalytics.summary.labels.activeDrivers',
  pendingDrivers: 'adminAnalytics.summary.labels.pendingDrivers',
  totalVehicles: 'adminAnalytics.summary.labels.totalVehicles',
  activeVehicles: 'adminAnalytics.summary.labels.activeVehicles',
  totalVendors: 'adminAnalytics.summary.labels.totalVendors',
  activeVendors: 'adminAnalytics.summary.labels.activeVendors',
};

/** Zone map: first view (Hyderabad), how the demand circles look, and what is added to a zone name when it is looked up. */
export const ZONE_MAP_DEFAULT_CENTER: MapPoint = [17.385, 78.4867];
export const ZONE_MAP_DEFAULT_ZOOM = 11;
export const ZONE_MAP_SINGLE_ZONE_ZOOM = 13;
export const ZONE_MAP_FIT_PADDING = 60;
export const ZONE_MAP_FIT_MAX_ZOOM = 13;
export const ZONE_MAP_CREATE_DELAY_MS = 120;
export const ZONE_GEOCODE_SUFFIX = ', Hyderabad, India';

/** Demand colour by intensity (0 to 1): hot above the first limit, warm above the second, cool below. */
export const ZONE_INTENSITY_HOT_LIMIT = 0.65;
export const ZONE_INTENSITY_WARM_LIMIT = 0.35;
export const ZONE_COLOR_HOT = '#ef4444';
export const ZONE_COLOR_WARM = '#f59e0b';
export const ZONE_COLOR_COOL = '#60a5fa';

/** Circle radii in metres: outer glow, mid ring (each grows with intensity) and the core dot size in pixels. */
export const ZONE_OUTER_RADIUS_BASE_M = 2800;
export const ZONE_OUTER_RADIUS_GROWTH_M = 2200;
export const ZONE_MID_RADIUS_BASE_M = 900;
export const ZONE_MID_RADIUS_GROWTH_M = 900;
export const ZONE_OUTER_FILL_BASE = 0.07;
export const ZONE_OUTER_FILL_GROWTH = 0.1;
export const ZONE_MID_FILL_BASE = 0.14;
export const ZONE_MID_FILL_GROWTH = 0.18;
export const ZONE_CORE_RADIUS_BASE_PX = 6;
export const ZONE_CORE_RADIUS_GROWTH_PX = 9;
