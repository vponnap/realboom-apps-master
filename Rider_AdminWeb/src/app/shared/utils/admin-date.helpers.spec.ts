import { describe, expect, it, vi } from 'vitest';
import { RouTimezoneService } from 'rou-shared-lib';
import { formatAdminDate, formatAdminDateTime } from './admin-date.helpers';

/** The real timezone service formats with Intl; a stub that does the same in a fixed zone keeps this test about the format. */
function zone(timeZone: string) {
  return {
    formatLocale: vi.fn((value: unknown, kind: string, options?: Intl.DateTimeFormatOptions, locale?: string | string[]) =>
      new Date(value as string).toLocaleString(locale, { ...options, timeZone })),
  } as unknown as RouTimezoneService;
}

describe('admin date helpers', () => {
  it('writes a moment day first with the month in letters and a 24-hour clock', () => {
    // 2026-11-06T14:58:30Z is 20:28 in India, already 6 November there.
    expect(formatAdminDateTime(zone('Asia/Kolkata'), '2026-11-06T14:58:30Z')).toBe('06 Nov 2026, 20:28');
  });

  it('shows the same moment on the same day for the same person on every screen', () => {
    const z = zone('Asia/Kolkata');
    expect(formatAdminDateTime(z, '2026-11-07T04:57:16Z')).toBe('07 Nov 2026, 10:27');
    expect(formatAdminDate(z, '2026-11-07T04:57:16Z')).toBe('07 Nov 2026');
  });

  it('follows the timezone the person works in', () => {
    expect(formatAdminDateTime(zone('UTC'), '2026-11-06T14:58:30Z')).toBe('06 Nov 2026, 14:58');
  });

  it('passes an empty value on to the timezone service, which returns nothing for it', () => {
    const z = { formatLocale: vi.fn().mockReturnValue('') } as unknown as RouTimezoneService;
    expect(formatAdminDateTime(z, null)).toBe('');
    expect(formatAdminDate(z, undefined)).toBe('');
  });
});
