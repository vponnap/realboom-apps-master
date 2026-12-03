/** One online driver as Rider_LocationService reports it (`GET /location/drivers/live`). */
export interface LiveDriver {
  driverId: string;
  latitude: number;
  longitude: number;
  /** Epoch milliseconds of the last position report. */
  lastSeenMs: number;
}

/** One page of live drivers; `page` is zero-based, as sent by the server. */
export interface LiveDriversPage {
  items: LiveDriver[];
  page: number;
  size: number;
  /** Drivers live at query time, before paging. */
  total: number;
  activeWithinSeconds: number;
  /** Server time of the snapshot, epoch milliseconds. */
  generatedAtMs: number;
}
