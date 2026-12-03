import { RouStatTone } from 'rou-shared-lib';

export interface RideFilterOption {
  /** Filter code used by the component logic (never translated). */
  value: string;
  labelKey: string;
}

export const RIDE_FILTERS: RideFilterOption[] = [
  { value: 'all', labelKey: 'scheduledCabs.filters.all' },
  { value: 'today', labelKey: 'scheduledCabs.filters.today' },
  { value: 'upcoming', labelKey: 'scheduledCabs.filters.upcoming' },
  { value: 'overdue', labelKey: 'scheduledCabs.filters.overdue' },
];

export const SCHEDULED_CABS_PAGE_SIZE_OPTIONS = [10, 20, 50, 100];

/** Placeholder for a missing value in a cell. */
export const SCHEDULED_CABS_NO_VALUE = '—';

/** Characters of the drop location shown in the station cell before it is cut. */
export const SCHEDULED_CABS_DROP_PREVIEW_LENGTH = 40;

/** Characters of a user id shown when the booking carries no user profile. */
export const SCHEDULED_CABS_USER_ID_PREVIEW_LENGTH = 12;

/** Columns of the scheduled cabs table (translation key of the heading; the cell text is built in the component). */
export const SCHEDULED_CABS_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'scheduledAt', labelKey: 'scheduledCabs.table.arrivalTime' },
  { key: 'pnrNumber', labelKey: 'scheduledCabs.table.pnrTrain' },
  { key: 'arrivalStation', labelKey: 'scheduledCabs.table.station' },
  { key: 'user.name', labelKey: 'scheduledCabs.table.customer' },
  { key: 'vehicleType', labelKey: 'scheduledCabs.table.vehicle' },
  { key: 'paymentMethod', labelKey: 'scheduledCabs.table.payment' },
  { key: 'createdAt', labelKey: 'scheduledCabs.table.bookedAt' },
];

/** Which headline number each stat card shows above the table. */
export type ScheduledCabsStatField = 'total' | 'today' | 'upcoming' | 'overdue';

export const SCHEDULED_CABS_STAT_CARDS: readonly { field: ScheduledCabsStatField; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'total', labelKey: 'scheduledCabs.stats.totalScheduled', icon: 'bi-calendar-event-fill', tone: 'blue' },
  { field: 'today', labelKey: 'scheduledCabs.stats.todaysPickups', icon: 'bi-calendar-check-fill', tone: 'green' },
  { field: 'upcoming', labelKey: 'scheduledCabs.stats.upcoming', icon: 'bi-calendar-week-fill', tone: 'orange' },
  { field: 'overdue', labelKey: 'scheduledCabs.stats.overdue', icon: 'bi-clock-history', tone: 'purple' },
];
