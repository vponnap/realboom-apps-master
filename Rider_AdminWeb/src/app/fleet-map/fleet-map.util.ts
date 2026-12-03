import { FLEET_MAP_STALE_AFTER_SECONDS } from './fleet-map.constants';
import { LiveDriver } from './fleet-map.models';

/** Seconds since the driver's last position report, never negative (device and server clocks may differ). */
export function secondsSinceSeen(driver: LiveDriver, nowMs: number): number {
  return Math.max(0, Math.round((nowMs - driver.lastSeenMs) / 1000));
}

/** True when the last report is older than {@link FLEET_MAP_STALE_AFTER_SECONDS}. */
export function isStale(driver: LiveDriver, nowMs: number): boolean {
  return secondsSinceSeen(driver, nowMs) > FLEET_MAP_STALE_AFTER_SECONDS;
}

/** Drivers with finite coordinates inside the valid latitude/longitude range; anything else cannot be drawn. */
export function drawableDrivers(drivers: readonly LiveDriver[]): LiveDriver[] {
  return drivers.filter(
    (d) =>
      Number.isFinite(d.latitude) &&
      Number.isFinite(d.longitude) &&
      Math.abs(d.latitude) <= 90 &&
      Math.abs(d.longitude) <= 180,
  );
}
