import { RouStatTone } from 'rou-shared-lib';
import { StatusTone } from '../shared/ui/ui.constants';

/** Columns of the rides list (translation key of the heading; the cell text is built in the component). */
export const RIDE_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'id', labelKey: 'rides.table.rideId' },
  { key: 'createdAt', labelKey: 'rides.table.dateTime' },
  { key: 'user.name', labelKey: 'rides.table.passengerDriver' },
  { key: 'pickupAddress', labelKey: 'rides.table.route' },
  { key: 'vehicleType', labelKey: 'rides.table.vehicle' },
  { key: 'totalFare', labelKey: 'rides.table.fare' },
  { key: 'status', labelKey: 'rides.table.status' },
];

/** Which headline number each stat card shows above the rides list. */
export type RideStatField = 'total' | 'inProgress' | 'completed' | 'cancelled';

export const RIDE_STAT_CARDS: readonly { field: RideStatField; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'total', labelKey: 'rides.stats.totalRides', icon: 'bi-car-front-fill', tone: 'blue' },
  { field: 'inProgress', labelKey: 'rides.stats.liveThisPage', icon: 'bi-broadcast', tone: 'orange' },
  { field: 'completed', labelKey: 'rides.stats.completedThisPage', icon: 'bi-check-circle-fill', tone: 'green' },
  { field: 'cancelled', labelKey: 'rides.stats.cancelledThisPage', icon: 'bi-x-circle-fill', tone: 'purple' },
];

/** How often the rides list silently refreshes while the screen is open. */
export const RIDES_REFRESH_INTERVAL_MS = 5000;

/** Width of the ride detail side drawer, in px. */
export const RIDES_DRAWER_WIDTH = 560;

/** Characters of a ride/user/driver id shown before it is shortened. */
export const RIDE_SHORT_ID_LENGTH = 8;

/** Placeholder for a missing value in a cell or detail row. */
export const RIDE_NO_VALUE = '—';

/** Status codes RideService/Admin return, normalised to lower case (see {@link normaliseRideStatus}). */
export const RIDE_STATUS_PENDING = 'pending';
export const RIDE_STATUS_SCHEDULED = 'scheduled';
export const RIDE_STATUS_IN_PROGRESS = 'in_progress';
export const RIDE_STATUS_COMPLETED = 'completed';
export const RIDE_STATUS_CANCELLED = 'cancelled';

/** Badge colour per status. Unknown codes fall back to neutral. */
export const RIDE_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  [RIDE_STATUS_PENDING]: 'neutral',
  [RIDE_STATUS_SCHEDULED]: 'info',
  [RIDE_STATUS_IN_PROGRESS]: 'warning',
  [RIDE_STATUS_COMPLETED]: 'success',
  [RIDE_STATUS_CANCELLED]: 'danger',
};

/** Translation key per status. Unknown codes show the raw code. */
export const RIDE_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  [RIDE_STATUS_PENDING]: 'adminRides.status.pending',
  [RIDE_STATUS_SCHEDULED]: 'adminRides.status.scheduled',
  [RIDE_STATUS_IN_PROGRESS]: 'adminRides.status.inProgress',
  [RIDE_STATUS_COMPLETED]: 'adminRides.status.completed',
  [RIDE_STATUS_CANCELLED]: 'adminRides.status.cancelled',
};

/** Bootstrap icon per status, shown inside the badge. */
export const RIDE_STATUS_ICONS: Readonly<Record<string, string>> = {
  [RIDE_STATUS_PENDING]: 'bi-hourglass-split',
  [RIDE_STATUS_SCHEDULED]: 'bi-calendar-event',
  [RIDE_STATUS_IN_PROGRESS]: 'bi-broadcast',
  [RIDE_STATUS_COMPLETED]: 'bi-check-circle-fill',
  [RIDE_STATUS_CANCELLED]: 'bi-x-circle-fill',
};

/** Options of the status filter (value sent to the API, translation key of its label). */
export const RIDE_STATUS_FILTER_OPTIONS: ReadonlyArray<{ value: string; label: string }> = [
  { value: '', label: 'rides.filters.statusOptions.all' },
  { value: RIDE_STATUS_SCHEDULED, label: 'rides.filters.statusOptions.scheduled' },
  { value: RIDE_STATUS_IN_PROGRESS, label: 'rides.filters.statusOptions.inProgress' },
  { value: RIDE_STATUS_COMPLETED, label: 'rides.filters.statusOptions.completed' },
  { value: RIDE_STATUS_CANCELLED, label: 'rides.filters.statusOptions.cancelled' },
];

/** Options of the vehicle type filter (value sent to the API, translation key of its label). */
export const RIDE_VEHICLE_TYPE_FILTER_OPTIONS: ReadonlyArray<{ value: string; label: string }> = [
  { value: '', label: 'rides.filters.vehicleTypeOptions.all' },
  { value: 'Bike', label: 'fleet.vehicleTypes.bike' },
  { value: 'Auto', label: 'fleet.vehicleTypes.auto' },
  { value: 'Cab Economy', label: 'fleet.vehicleTypes.cabEconomy' },
  { value: 'Cab Premium', label: 'fleet.vehicleTypes.cabPremium' },
  { value: 'Battery Cab', label: 'fleet.vehicleTypes.batteryCab' },
];

/** Lower-cases a status code so 'IN_PROGRESS' and 'in_progress' are treated alike. */
export function normaliseRideStatus(status: string | null | undefined): string {
  return (status ?? '').trim().toLowerCase();
}

/** Name of the route parameter carrying the ride id on the ride page. */
export const RIDE_DETAIL_ID_PARAM = 'id';

/** HTTP status the admin API answers for a ride that does not exist. */
export const RIDE_NOT_FOUND_STATUS = 404;
