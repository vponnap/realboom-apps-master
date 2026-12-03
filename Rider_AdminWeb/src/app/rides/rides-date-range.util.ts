/** Date-range helpers of the rides filter bar. Inputs are `yyyy-MM-dd` strings from `<input type="date">`. */

const DATE_ONLY = /^(\d{4})-(\d{2})-(\d{2})$/;

function parts(value: string): [number, number, number] | null {
  const m = DATE_ONLY.exec(value);
  return m ? [Number(m[1]), Number(m[2]) - 1, Number(m[3])] : null;
}

/** Start of the given local day as an ISO instant (what the API's `from` expects), or null for blank/invalid. */
export function startOfDayIso(value: string | null | undefined): string | null {
  const p = value ? parts(value) : null;
  return p ? new Date(p[0], p[1], p[2], 0, 0, 0, 0).toISOString() : null;
}

/** Last millisecond of the given local day as an ISO instant (what the API's `to` expects), or null. */
export function endOfDayIso(value: string | null | undefined): string | null {
  const p = value ? parts(value) : null;
  return p ? new Date(p[0], p[1], p[2], 23, 59, 59, 999).toISOString() : null;
}

/** True when both bounds are set and the start is after the end (lexical order is correct for `yyyy-MM-dd`). */
export function isRangeInverted(from: string | null | undefined, to: string | null | undefined): boolean {
  return !!from && !!to && from > to;
}
