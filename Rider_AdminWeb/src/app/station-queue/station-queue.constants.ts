import { RouStatTone } from 'rou-shared-lib';

export interface QueueFilterOption {
  /** Filter code used by the component logic (never translated). */
  value: string;
  labelKey: string;
}

export const QUEUE_FILTERS: QueueFilterOption[] = [
  { value: 'all', labelKey: 'stationQueue.filters.all' },
  { value: 'active', labelKey: 'stationQueue.filters.active' },
  { value: 'empty', labelKey: 'stationQueue.filters.empty' },
];

export const STATION_QUEUE_PAGE_SIZE_OPTIONS = [10, 20, 50, 100];

/** Columns of the queue table (translation key of the heading; the cell text is built in the component). */
export const STATION_QUEUE_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'stationName', labelKey: 'stationQueue.table.station' },
  { key: 'position', labelKey: 'stationQueue.table.position' },
  { key: 'driverId', labelKey: 'stationQueue.table.driverId' },
  { key: 'vehicleType', labelKey: 'stationQueue.table.vehicle' },
  { key: 'joinedAt', labelKey: 'stationQueue.table.waitTime' },
];

/** Which headline number each stat card shows above the queue table. */
export type StationQueueStatField = 'totalDrivers' | 'activeStations' | 'totalStations' | 'queueEntries';

export const STATION_QUEUE_STAT_CARDS: readonly { field: StationQueueStatField; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'totalDrivers', labelKey: 'stationQueue.stats.totalDriversQueued', icon: 'bi-people-fill', tone: 'blue' },
  { field: 'activeStations', labelKey: 'stationQueue.stats.activeStations', icon: 'bi-broadcast', tone: 'green' },
  { field: 'totalStations', labelKey: 'stationQueue.stats.totalStations', icon: 'bi-building', tone: 'orange' },
  { field: 'queueEntries', labelKey: 'stationQueue.stats.queueEntries', icon: 'bi-list-ol', tone: 'purple' },
];

/** Placeholder for a missing value in a cell. */
export const STATION_QUEUE_NO_VALUE = '—';
