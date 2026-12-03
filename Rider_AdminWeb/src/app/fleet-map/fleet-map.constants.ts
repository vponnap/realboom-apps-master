/**
 * Constants of the live fleet map. The screen key (admin.fleet-map) lives in shared/constants/screen-keys.ts.
 */

/** How often the map refreshes while the screen is open. */
export const FLEET_MAP_POLL_MS = 15000;

/** Page sizes offered (the server caps the size at 500). */
export const FLEET_MAP_PAGE_SIZE_OPTIONS: readonly number[] = [100, 200, 500];
export const FLEET_MAP_DEFAULT_PAGE_SIZE = 200;

/** Activity windows offered, in seconds: a driver is shown when it pinged within the window. */
export const FLEET_MAP_ACTIVE_WINDOWS: readonly number[] = [60, 120, 300, 900];
export const FLEET_MAP_DEFAULT_ACTIVE_WINDOW = 120;

/** Initial view (India) used until the first drivers arrive. */
export const FLEET_MAP_DEFAULT_CENTER: readonly [number, number] = [20.5937, 78.9629];
export const FLEET_MAP_DEFAULT_ZOOM = 5;
/** Highest zoom applied when fitting the map to the drivers. */
export const FLEET_MAP_FIT_MAX_ZOOM = 15;

/** Driver marker style (circle markers, so no marker image assets are needed). */
export const FLEET_MAP_MARKER_STYLE = {
  radius: 7,
  color: '#ffffff',
  weight: 2,
  fillColor: '#0d6efd',
  fillOpacity: 0.9,
} as const;

/** A driver whose last report is older than this many seconds is drawn as stale. */
export const FLEET_MAP_STALE_AFTER_SECONDS = 60;
export const FLEET_MAP_STALE_MARKER_STYLE = { ...FLEET_MAP_MARKER_STYLE, fillColor: '#adb5bd' } as const;

/** Columns of the driver list under the map (translation key of the heading; the cell text is built in the component). */
export const FLEET_MAP_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'driverId', labelKey: 'adminFleetMap.cols.driver' },
  { key: 'latitude', labelKey: 'adminFleetMap.cols.position' },
  { key: 'lastSeenMs', labelKey: 'adminFleetMap.cols.lastSeen' },
];

/** Angular number format of a coordinate in the driver list. */
export const FLEET_MAP_COORDINATE_FORMAT = '1.4-4';

/** Translation key for a window option, e.g. `adminFleetMap.window.120`. */
export function fleetMapWindowKey(seconds: number): string {
  return `adminFleetMap.window.${seconds}`;
}
