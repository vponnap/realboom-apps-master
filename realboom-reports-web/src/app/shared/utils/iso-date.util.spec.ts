import { ISO_DATE_ONLY_PATTERN, toIsoDate } from './iso-date.util';

describe('iso-date util', () => {
  it('formats the local calendar date with zero padding', () => {
    expect(toIsoDate(new Date(2026, 0, 5, 23, 59))).toBe('2026-01-05');
    expect(toIsoDate(new Date(2026, 11, 31))).toBe('2026-12-31');
  });

  it('recognises a date-only value and rejects other shapes', () => {
    expect(ISO_DATE_ONLY_PATTERN.test('2026-10-24')).toBe(true);
    expect(ISO_DATE_ONLY_PATTERN.test('24/10/2026')).toBe(false);
    expect(ISO_DATE_ONLY_PATTERN.test('2026-10-24T10:00')).toBe(false);
  });
});
