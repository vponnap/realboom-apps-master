/**
 * The one way every admin screen writes a date, so the same moment never reads two ways on two pages ("11/6/2026, 8:28 PM"
 * month-first on one screen, "7/11/2026" day-first on another): "07 Nov 2026" and "07 Nov 2026, 20:28". The month is written in
 * letters and the day comes first in every language, so nobody can mistake the day for the month; the clock is 24-hour.
 * The locale only fixes the order and the English month names; the person's timezone is applied by the timezone service.
 */
export const ADMIN_DATE_LOCALE = 'en-GB';

export const ADMIN_DATE_OPTIONS: Readonly<Intl.DateTimeFormatOptions> = { day: '2-digit', month: 'short', year: 'numeric' };

export const ADMIN_DATE_TIME_OPTIONS: Readonly<Intl.DateTimeFormatOptions> = {
  day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false,
};
