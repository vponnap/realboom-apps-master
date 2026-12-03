import { DEFAULT_RANGE_DAYS } from './reports.constants';
import { ReportQuery } from './reports.models';

function pad(n: number): string {
  return n < 10 ? `0${n}` : `${n}`;
}

/** Local calendar date as yyyy-MM-dd. */
export function toIsoDate(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** The last `days` days ending today. */
export function defaultRange(today: Date = new Date(), days: number = DEFAULT_RANGE_DAYS): { from: string; to: string } {
  const from = new Date(today.getFullYear(), today.getMonth(), today.getDate() - days);
  return { from: toIsoDate(from), to: toIsoDate(today) };
}

/** True when both dates are set and `to` is not before `from` (yyyy-MM-dd compares lexically). */
export function isValidRange(from: string, to: string): boolean {
  return !!from && !!to && to >= from;
}

/** Query-string params of a report call. */
export function toParams(q: ReportQuery, format?: 'csv'): Record<string, string> {
  const params: Record<string, string> = { from_date: q.from, to_date: q.to, grouping: q.grouping };
  if (format) params['format'] = format;
  return params;
}

/** Bar width percent of `value` against `max` (min 2% for non-zero values so they stay visible). */
export function barPercent(value: number, max: number): number {
  if (!(max > 0) || !(value > 0)) return 0;
  return Math.max(2, Math.round((value / max) * 100));
}

export function maxOf(values: readonly number[]): number {
  return values.length ? Math.max(...values) : 0;
}
