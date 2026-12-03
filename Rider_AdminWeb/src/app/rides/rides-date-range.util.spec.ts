import { endOfDayIso, isRangeInverted, startOfDayIso } from './rides-date-range.util';

describe('rides date range util', () => {
  it('turns a local day into the start and end instants of that day', () => {
    const from = new Date(startOfDayIso('2026-03-05') as string);
    const to = new Date(endOfDayIso('2026-03-05') as string);
    expect([from.getFullYear(), from.getMonth(), from.getDate(), from.getHours(), from.getMinutes()]).toEqual([2026, 2, 5, 0, 0]);
    expect([to.getFullYear(), to.getMonth(), to.getDate(), to.getHours(), to.getMinutes(), to.getSeconds()]).toEqual([2026, 2, 5, 23, 59, 59]);
    expect(to.getTime()).toBeGreaterThan(from.getTime());
  });

  it('returns null for blank or malformed input', () => {
    expect(startOfDayIso('')).toBeNull();
    expect(startOfDayIso(null)).toBeNull();
    expect(endOfDayIso('05/03/2026')).toBeNull();
  });

  it('detects an inverted range only when both bounds are set', () => {
    expect(isRangeInverted('2026-03-06', '2026-03-05')).toBe(true);
    expect(isRangeInverted('2026-03-05', '2026-03-05')).toBe(false);
    expect(isRangeInverted('2026-03-05', '')).toBe(false);
    expect(isRangeInverted('', '2026-03-05')).toBe(false);
  });
});
