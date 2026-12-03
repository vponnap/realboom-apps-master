/** Translation keys for the fleet screens. Values sent to / received from the API stay untouched. */
import { RouStatTone } from 'rou-shared-lib';

/** Columns of the vehicle table (translation key of the heading; the cell text is built in the component). */
export const FLEET_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'vehicle_number', labelKey: 'fleet.table.vehicleInfo' },
  { key: 'vehicle_type', labelKey: 'fleet.table.typeModel' },
  { key: 'vendor_id', labelKey: 'fleet.table.vendorId' },
  { key: 'insurance_expiry', labelKey: 'fleet.table.insuranceExpiry' },
  { key: 'fitness_expiry', labelKey: 'fleet.table.fitnessExpiry' },
  { key: 'status', labelKey: 'fleet.table.status' },
];

/** Angular date format of the expiry columns. */
export const FLEET_EXPIRY_DATE_FORMAT = 'MMM dd, yyyy';

/** Which headline number each stat card shows above the vehicle table. */
export type FleetStatField = 'total' | 'active' | 'onTrip' | 'maintenance';

export const FLEET_STAT_CARDS: readonly { field: FleetStatField; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'total', labelKey: 'fleet.stats.totalFleet', icon: 'bi-truck-front-fill', tone: 'blue' },
  { field: 'active', labelKey: 'fleet.stats.activeThisPage', icon: 'bi-check-circle-fill', tone: 'green' },
  { field: 'onTrip', labelKey: 'fleet.stats.onTripThisPage', icon: 'bi-geo-alt-fill', tone: 'orange' },
  { field: 'maintenance', labelKey: 'fleet.stats.maintenanceAlerts', icon: 'bi-tools', tone: 'purple' },
];

export interface FleetStatusFilter {
  value: string;
  labelKey: string;
}

export const FLEET_STATUS_FILTERS: readonly FleetStatusFilter[] = [
  { value: '', labelKey: 'fleet.filters.all' },
  { value: 'active', labelKey: 'fleet.filters.active' },
  { value: 'available', labelKey: 'fleet.filters.available' },
  { value: 'on_trip', labelKey: 'fleet.filters.onTrip' },
  { value: 'suspended', labelKey: 'fleet.filters.suspended' },
];

/** Vehicle status (lower-case API value) -> display label key. */
export const FLEET_VEHICLE_STATUS_KEYS: Readonly<Record<string, string>> = {
  active: 'fleet.status.active',
  available: 'fleet.status.available',
  on_trip: 'fleet.status.onTrip',
  maintenance: 'fleet.status.maintenance',
  suspended: 'fleet.status.suspended',
  inactive: 'fleet.status.inactive',
  pending_verification: 'fleet.status.pendingVerification',
};

/** Vehicle type (upper-case API value) -> display label key. */
export const FLEET_VEHICLE_TYPE_KEYS: Readonly<Record<string, string>> = {
  BIKE: 'fleet.vehicleTypes.bike',
  AUTO: 'fleet.vehicleTypes.auto',
  CAB_ECONOMY: 'fleet.vehicleTypes.cabEconomy',
  CAB_PREMIUM: 'fleet.vehicleTypes.cabPremium',
  BATTERY_CAB: 'fleet.vehicleTypes.batteryCab',
};

export const FLEET_PAGE_SIZE_OPTIONS: readonly number[] = [10, 20, 50, 100];

/** Returns the label key for a status; falls back to the raw value (ngx-translate echoes unknown keys). */
export function fleetStatusKey(status: string | null | undefined): string {
  const s = status ?? '';
  return FLEET_VEHICLE_STATUS_KEYS[s.toLowerCase()] ?? s;
}

export function fleetVehicleTypeKey(type: string | null | undefined): string {
  const t = type ?? '';
  return FLEET_VEHICLE_TYPE_KEYS[t.toUpperCase()] ?? t;
}
