import { MEMBER_ERROR_KEYS, MEMBER_FALLBACK_ERROR_KEY } from './franchise-members.constants';

/** The translation key of the message for a failed member list, from the HTTP status of the answer. */
export function memberErrorKey(status: number | undefined): string {
  return (status !== undefined && MEMBER_ERROR_KEYS[status]) || MEMBER_FALLBACK_ERROR_KEY;
}

/** The yyyy-MM-dd day of an ISO instant (UTC); empty when there is none. */
export function dayOf(instant: string | null | undefined, zone?: string | null): string {
  if (!instant) {
    return '';
  }
  const date = new Date(instant);
  if (zone && !Number.isNaN(date.getTime())) {
    try {
      // en-CA writes yyyy-MM-dd; the day is the reader's day in the zone, not the UTC day (which lags India by five and a half hours)
      return new Intl.DateTimeFormat('en-CA', { timeZone: zone, year: 'numeric', month: '2-digit', day: '2-digit' }).format(date);
    } catch {
      // an unknown zone: fall back to the UTC day below
    }
  }
  return instant.slice(0, 10);
}
