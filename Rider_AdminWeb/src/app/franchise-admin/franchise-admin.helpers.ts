import { RouAmount, RouAmountLike, rouAmountCode, rouAmountOrNull, rouAmountValue } from 'rou-shared-lib';
import { DAY_PATTERN, MONEY_PATTERN, RulePhase } from './franchise-admin.constants';
import { CommissionLine, DefaultPlanResult, EventTypeEntry, FeeTerms, NamedPlanOption, RuleRow, RuleScope } from './franchise-admin.models';

/** Pure helpers of the franchise screens. Money is only displayed or compared as whole minor units; it is never computed. */

/**
 * The event type codes a commission plan for this vertical may name, from the organization's catalog: the switched-on codes of the
 * application whose code is the vertical, or every switched-on code when no application matches (a vertical such as RIDE that is
 * not an application code). Sorted, without repeats.
 */
export function eventTypeOptionsFor(catalog: readonly EventTypeEntry[], vertical: string | null | undefined): string[] {
  const active = catalog.filter((entry) => entry.active);
  const app = (vertical ?? '').trim().toUpperCase();
  const own = active.filter((entry) => entry.applicationCode.toUpperCase() === app);
  return [...new Set((own.length ? own : active).map((entry) => entry.code))].sort();
}

/** How many default plans "apply default plans" created now and how many scopes kept the plan they already had. */
export function defaultPlanCounts(results: readonly DefaultPlanResult[] | null | undefined): { created: number; kept: number } {
  const all = results ?? [];
  const created = all.filter((result) => result.outcome === 'CREATED').length;
  return { created, kept: all.length - created };
}

/** The translation key for a code, or null when the map has none (the caller then shows the raw code). */
export function labelKey(map: Readonly<Record<string, string>>, code: string | null | undefined): string | null {
  return code ? map[code] ?? null : null;
}

/**
 * An amount for display with two decimals and its currency code; empty for no amount. {@code amount} is the API's `{ code, value }`
 * (its own code wins) or, during the rollout, a legacy bare number / numeric text shown in {@code currency}.
 */
export function formatMoney(amount: RouAmountLike, currency?: string | null, locale?: string): string {
  const value = rouAmountValue(amount);
  if (value === null) {
    return '';
  }
  const code = rouAmountCode(amount) || (currency ?? '').trim();
  try {
    return new Intl.NumberFormat(locale, {
      style: code ? 'currency' : 'decimal', currency: code || undefined, minimumFractionDigits: 2, maximumFractionDigits: 2,
    }).format(value);
  } catch {
    return code ? `${value.toFixed(2)} ${code}` : value.toFixed(2);
  }
}

/** Basis points as a percentage text: 1800 -> "18%", 125 -> "1.25%". Integer arithmetic only. */
export function formatBasisPoints(bp: number | null | undefined): string {
  if (bp === null || bp === undefined || !Number.isInteger(bp)) {
    return '';
  }
  const whole = Math.trunc(bp / 100);
  const rest = Math.abs(bp % 100);
  return rest === 0 ? `${whole}%` : `${whole}.${String(rest).padStart(2, '0').replace(/0$/, '')}%`;
}

/** Whole minor units (hundredths) of a money text such as "10.5"; null when it is not a valid amount. */
export function toMinorUnits(text: string | number | null | undefined): number | null {
  const value = String(text ?? '').trim();
  if (!MONEY_PATTERN.test(value)) {
    return null;
  }
  const [whole, fraction = ''] = value.split('.');
  return Number(whole) * 100 + Number(fraction.padEnd(2, '0'));
}

/** The number sent to the API for a money text (the API takes a JSON number with at most two decimals). */
export function moneyToNumber(text: string | number | null | undefined): number | undefined {
  const minor = toMinorUnits(text);
  return minor === null ? undefined : Number(String(text).trim());
}

/** The amount sent to the API for a money text: `{ code, value }` in {@code currency}, or undefined when the text is not an amount. */
export function moneyToAmount(text: string | number | null | undefined, currency: string | null | undefined): RouAmount | undefined {
  return rouAmountOrNull(moneyToNumber(text), currency) ?? undefined;
}

/** A money value from the API (`{ code, value }` or a legacy bare number) as the text the form edits. */
export function moneyToText(value: RouAmountLike): string {
  const amount = rouAmountValue(value);
  return amount === null ? '' : String(amount);
}

/** Today as yyyy-MM-dd in UTC. Rule days are business-zone days now: use {@link todayInZone} for "today" on a screen. */
export function todayUtc(now: Date = new Date()): string {
  return now.toISOString().slice(0, 10);
}

/**
 * Today as yyyy-MM-dd in the given IANA time zone (the user's or organisation's, e.g. Asia/Kolkata), so the day a rule is looked up for
 * and the day a rule counts as started are the reader's day, not the UTC day (which lags India by five and a half hours). A blank
 * zone means the browser's own; a zone the browser does not know falls back to UTC.
 */
export function todayInZone(zone: string | null | undefined, now: Date = new Date()): string {
  try {
    const parts = new Intl.DateTimeFormat('en-US', { timeZone: zone?.trim() || undefined, year: 'numeric', month: '2-digit', day: '2-digit' })
      .formatToParts(now);
    const part = (type: string): string => parts.find((p) => p.type === type)?.value ?? '';
    const day = `${part('year')}-${part('month')}-${part('day')}`;
    return DAY_PATTERN.test(day) ? day : todayUtc(now);
  } catch {
    return todayUtc(now);
  }
}

/** The day after a yyyy-MM-dd day (UTC); empty for text that is not a day. */
export function nextDay(day: string): string {
  if (!DAY_PATTERN.test(day)) {
    return '';
  }
  const date = new Date(`${day}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + 1);
  return date.toISOString().slice(0, 10);
}

/** Whether a row has not started, is in force or has ended on {@code today}. */
export function rulePhase(row: Pick<RuleRow, 'effectiveFrom' | 'effectiveTo'>, today: string): RulePhase {
  if (row.effectiveFrom > today) {
    return 'UPCOMING';
  }
  if (row.effectiveTo && row.effectiveTo < today) {
    return 'ENDED';
  }
  return 'IN_FORCE';
}

/**
 * The parts of a scope that are set, in the order franchise, named plan, city, place type, country, vertical. {@code placeLabel} turns the
 * place type code into text for the reader, {@code planLabel} a named plan's code into its name, {@code eventLabel} an event type code into
 * its label; the other parts are data and shown as they are.
 */
export function scopeParts(
  scope: RuleScope | null | undefined,
  placeLabel: (code: string) => string = (code) => code,
  franchiseLabel: (franchiseId: string) => string = (franchiseId) => franchiseId,
  planLabel: (planCode: string) => string = (planCode) => planCode,
  eventLabel: (code: string) => string = (code) => code,
): string[] {
  const placeType = scope?.placeType ? placeLabel(scope.placeType) : undefined;
  const franchise = scope?.franchiseId ? franchiseLabel(scope.franchiseId) : undefined;
  const plan = scope?.level === 'PLAN' && scope.planCode ? planLabel(scope.planCode) : undefined;
  const eventType = scope?.eventType ? eventLabel(scope.eventType) : undefined;
  return [franchise, plan, scope?.cityCode, placeType, scope?.countryCode, eventType, scope?.vertical].filter((part): part is string => !!part);
}

/** What a named plan is called on screen: its name, or its code when it has no name. */
export function namedPlanLabel(planCode: string | null | undefined, planName: string | null | undefined): string {
  return planName?.trim() || planCode?.trim() || '';
}

/**
 * The named plans among rows of the PLAN level, one per plan code (a plan has a row per version), in the order first seen; the name
 * is the first non-blank one found, else the code. Rows of other levels are skipped.
 */
export function namedPlanOptions(rows: readonly Pick<RuleRow, 'scope' | 'planName'>[] | null | undefined): NamedPlanOption[] {
  const byCode = new Map<string, NamedPlanOption>();
  for (const row of rows ?? []) {
    const code = row.scope?.level === 'PLAN' ? row.scope.planCode?.trim() : '';
    if (!code) {
      continue;
    }
    const name = row.planName?.trim() ?? '';
    const known = byCode.get(code);
    if (!known) {
      byCode.set(code, { code, name: name || code });
    } else if (known.name === code && name) {
      known.name = name;
    }
  }
  return [...byCode.values()];
}

/** Drops blank, null, undefined and non-finite values from a request object (shallow). */
export function compact<T extends object>(source: T): { [K in keyof T]?: NonNullable<T[K]> } {
  const out: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(source)) {
    if (value === null || value === undefined || value === '' || (typeof value === 'number' && !Number.isFinite(value))) {
      continue;
    }
    out[key] = value;
  }
  return out as { [K in keyof T]?: NonNullable<T[K]> };
}

/** The sum of the active PERCENTAGE lines in basis points (the plan must make 10000; the server is the authority). */
export function percentageSum(lines: readonly Pick<CommissionLine, 'valueType' | 'basisPoints' | 'active'>[]): number {
  return lines
    .filter((line) => line.active && line.valueType === 'PERCENTAGE')
    .reduce((total, line) => total + (Number.isInteger(line.basisPoints) ? (line.basisPoints as number) : 0), 0);
}

/** A short text of a fee: "1,000.00 INR" for FIXED, "18% of ..." for PERCENTAGE needs a label for the base (done in the screen). */
export function describeFee(terms: FeeTerms | null | undefined, currency?: string): { fixed: string; percentage: string } {
  if (!terms) {
    return { fixed: '', percentage: '' };
  }
  return {
    fixed: terms.feeType === 'FIXED' ? formatMoney(terms.fixedAmount, currency) : '',
    percentage: terms.feeType === 'PERCENTAGE' ? formatBasisPoints(terms.percentageBp) : '',
  };
}

/** The message a 409 carries when the lock version was stale. */
export function isStaleVersion(message: string | undefined, marker: string): boolean {
  return !!message && message.toLowerCase().includes(marker);
}

/** Total pages for a list of {@code total} rows at {@code size} per page. */
export function pageCount(total: number, size: number): number {
  return Math.max(1, Math.ceil(total / Math.max(size, 1)));
}
