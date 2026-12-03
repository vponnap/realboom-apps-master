const MILLIS_PER_YEAR = 365.25 * 24 * 60 * 60 * 1000;

/** Whole years between the given date of birth and now. */
export function ageFromDateOfBirth(dateOfBirth: string, now: number = Date.now()): number {
  return Math.floor((now - new Date(dateOfBirth).getTime()) / MILLIS_PER_YEAR);
}
