/** Longest note the service accepts. */
export const PERIOD_NOTE_MAX = 500;

/** The latest day that can be closed: yesterday (UTC), because the service only closes a day that is over. */
export function latestClosableDay(now: Date): string {
  const yesterday = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() - 1));
  return yesterday.toISOString().slice(0, 10);
}
