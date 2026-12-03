/** Constants for the Service Registry screen. */

/** How often the screen re-reads the registry while auto-refresh is on. */
export const REGISTRY_REFRESH_MS = 30_000;

/** Eureka instance statuses the screen can filter by, in display order (values are never translated). */
export const REGISTRY_STATUSES: readonly string[] = ['UP', 'DOWN', 'STARTING', 'OUT_OF_SERVICE', 'UNKNOWN'];

export type StatusTone = 'success' | 'danger' | 'warning' | 'neutral';

/** Status -> pill colour. Anything not listed is neutral. */
export const REGISTRY_STATUS_TONE: Record<string, StatusTone> = {
  UP: 'success',
  DOWN: 'danger',
  STARTING: 'warning',
  OUT_OF_SERVICE: 'warning',
  UNKNOWN: 'neutral',
};

/** Translation key for a status label: serviceRegistry.statuses.<status>. */
export const REGISTRY_STATUS_KEY_PREFIX = 'serviceRegistry.statuses.';
