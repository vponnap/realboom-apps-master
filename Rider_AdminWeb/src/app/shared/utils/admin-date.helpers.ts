import { RouTimezoneService } from 'rou-shared-lib';
import { ADMIN_DATE_LOCALE, ADMIN_DATE_OPTIONS, ADMIN_DATE_TIME_OPTIONS } from '../constants/admin-date.constants';

/** What the helpers need from the timezone service (so a test can pass a stub). */
export type AdminDateFormatter = Pick<RouTimezoneService, 'formatLocale'>;

/** A moment as "07 Nov 2026, 20:28" in the person's timezone; '' for an empty or invalid value. */
export function formatAdminDateTime(zone: AdminDateFormatter, value: unknown): string {
  return zone.formatLocale(value, 'datetime', { ...ADMIN_DATE_TIME_OPTIONS }, ADMIN_DATE_LOCALE);
}

/** A day as "07 Nov 2026" in the person's timezone; '' for an empty or invalid value. */
export function formatAdminDate(zone: AdminDateFormatter, value: unknown): string {
  return zone.formatLocale(value, 'date', { ...ADMIN_DATE_OPTIONS }, ADMIN_DATE_LOCALE);
}
