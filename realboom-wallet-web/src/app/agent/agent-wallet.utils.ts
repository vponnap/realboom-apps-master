import { RouAmountLike, formatLocaleInZone, rouAmountCode, rouAmountValue, rouFormatAmount, rouRoundAmount, rouToAmount } from 'rou-shared-lib';
import { HttpErrorResponse } from '@angular/common/http';
import { AgentApp, AgentLedgerAccount, AgentPerAppRow, AgentTransactionFilters, AppTotals, EntryView } from './agent-wallet.models';
import {
  AMOUNT_DISPLAY_LOCALE,
  AMOUNT_PATTERN,
  AMOUNT_SCALE,
  EMPTY_VALUE,
  GENERIC_ERROR_KEY,
  HTTP_SERVICE_UNAVAILABLE,
  WALLET_ERROR_KEYS,
} from './agent-wallet.constants';
import { WALLET_CURRENCY } from '../shared/constants/currency.constants';

/**
 * Amount helpers. The wallet API sends amounts as `{ code, value }` (money stage 3; legacy decimal strings are still read
 * during the rollout). Typed amounts stay text; all arithmetic is done in integer minor units (BigInt), never parseFloat.
 */

const DECIMAL_STRING = /^(-)?(\d+)(?:\.(\d+))?$/;
const MINOR_FACTOR = 10n ** BigInt(AMOUNT_SCALE);

/**
 * An amount -> minor units: `{ code, value }` or a number is rounded half up; text ("1234.5" -> 123450n) is read exactly with
 * extra decimals truncated. Null when there is no amount or the text is not a decimal number.
 */
export function toMinorUnits(value: RouAmountLike): bigint | null {
  if (value !== null && value !== undefined && typeof value !== 'string') {
    const amount = rouAmountValue(value);
    return amount === null ? null : BigInt(Math.round(rouRoundAmount(amount, AMOUNT_SCALE) * Number(MINOR_FACTOR)));
  }
  const match = DECIMAL_STRING.exec((value ?? '').trim());
  if (!match) return null;
  const [, sign, whole, fraction = ''] = match;
  const minor = BigInt(whole) * MINOR_FACTOR + BigInt(fraction.padEnd(AMOUNT_SCALE, '0').slice(0, AMOUNT_SCALE));
  return sign ? -minor : minor;
}

/** 123450n -> "1234.50". */
export function fromMinorUnits(minor: bigint): string {
  const negative = minor < 0n;
  const abs = negative ? -minor : minor;
  const whole = abs / MINOR_FACTOR;
  const fraction = (abs % MINOR_FACTOR).toString().padStart(AMOUNT_SCALE, '0');
  return `${negative ? '-' : ''}${whole}.${fraction}`;
}

/** The amount typed into a form as the API's 2-decimal string, or null when it is not a positive amount. */
export function normalizeAmountInput(value: string | null | undefined): string | null {
  const text = (value ?? '').trim();
  if (!AMOUNT_PATTERN.test(text)) return null;
  const minor = toMinorUnits(text);
  return minor !== null && minor > 0n ? fromMinorUnits(minor) : null;
}

/** Exact sum of amounts as decimal text (unparseable values count as zero). */
export function sumAmounts(values: readonly RouAmountLike[]): string {
  return fromMinorUnits(values.reduce((total, value) => total + (toMinorUnits(value) ?? 0n), 0n));
}

/** -1, 0 or 1 like a comparator; null when either side is not a number. */
export function compareAmounts(a: RouAmountLike, b: RouAmountLike): number | null {
  const left = toMinorUnits(a);
  const right = toMinorUnits(b);
  if (left === null || right === null) return null;
  return left === right ? 0 : left < right ? -1 : 1;
}

/**
 * An amount grouped with its decimals and no currency symbol ("1234567.5" -> "12,34,567.50"). `{ code, value }` uses the
 * shared money formatting; legacy text is formatted exactly on the text. Non-numbers are shown as-is.
 */
export function formatAmount(value: RouAmountLike): string {
  if (value === null || value === undefined || value === '') return EMPTY_VALUE;
  if (typeof value !== 'string') {
    const amount = rouAmountValue(value);
    return amount === null ? EMPTY_VALUE : rouFormatAmount(amount, rouAmountCode(value, WALLET_CURRENCY.code), AMOUNT_DISPLAY_LOCALE);
  }
  const minor = toMinorUnits(value);
  if (minor === null) return value;
  const [whole, fraction] = fromMinorUnits(minor).split('.');
  const negative = whole.startsWith('-');
  const grouped = new Intl.NumberFormat(AMOUNT_DISPLAY_LOCALE).format(BigInt(negative ? whole.slice(1) : whole));
  return `${negative ? '-' : ''}${grouped}.${fraction}`;
}

/** The translation key for {@code code} in {@code keys}, or null when the code has no label (show it raw). */
export function labelKeyFor(keys: Readonly<Record<string, string>>, code: string | null | undefined): string | null {
  return code && Object.hasOwn(keys, code) ? keys[code] : null;
}

/** The wallet `errorCode` of a failed call, from the CommonResponseObject error body. */
export function walletErrorCode(error: unknown): string | null {
  if (!(error instanceof HttpErrorResponse)) return null;
  const body: unknown = error.error;
  if (body && typeof body === 'object' && 'errorCode' in body) {
    const code = (body as { errorCode?: unknown }).errorCode;
    if (typeof code === 'string' && code) return code;
  }
  return error.status === HTTP_SERVICE_UNAVAILABLE ? 'DOWNSTREAM_UNAVAILABLE' : null;
}

/** Translation key of the message to show for a failed wallet call. */
export function walletErrorKey(error: unknown): string {
  const code = walletErrorCode(error);
  return code && Object.hasOwn(WALLET_ERROR_KEYS, code) ? WALLET_ERROR_KEYS[code] : GENERIC_ERROR_KEY;
}

/** `YYYY-MM-DD` from a date input as the start of that day in UTC (ISO-8601), or undefined when empty. */
export function dayStartIso(day: string): string | undefined {
  return day ? `${day}T00:00:00Z` : undefined;
}

/** `YYYY-MM-DD` from a date input as the end of that day in UTC (ISO-8601), or undefined when empty. */
export function dayEndIso(day: string): string | undefined {
  return day ? `${day}T23:59:59Z` : undefined;
}

/** Local date-time text for an ISO timestamp. */
export function formatDateTime(iso: string | null | undefined, zone?: string | null): string {
  if (!iso) return EMPTY_VALUE;
  return formatLocaleInZone(iso, 'datetime', undefined, undefined, zone) || iso;
}

/** Float and earnings per-app totals merged into one row per app (apps in first-seen order). */
export function mergePerApp(floatPerApp: readonly AppTotals[], earningsPerApp: readonly AppTotals[]): AgentPerAppRow[] {
  const zero = rouToAmount(0, WALLET_CURRENCY.code);
  const rows = new Map<string, AgentPerAppRow>();
  const row = (appCode: string): AgentPerAppRow => {
    let existing = rows.get(appCode);
    if (!existing) {
      existing = { appCode, floatCredit: zero, floatDebit: zero, earningsCredit: zero, lastEntryAt: null };
      rows.set(appCode, existing);
    }
    return existing;
  };
  const later = (a: string | null, b: string | null): string | null => (!a ? b : !b ? a : a > b ? a : b);
  for (const totals of floatPerApp) {
    const r = row(totals.appCode);
    r.floatCredit = rouToAmount(totals.totalCredit, WALLET_CURRENCY.code);
    r.floatDebit = rouToAmount(totals.totalDebit, WALLET_CURRENCY.code);
    r.lastEntryAt = later(r.lastEntryAt, totals.lastEntryAt);
  }
  for (const totals of earningsPerApp) {
    const r = row(totals.appCode);
    r.earningsCredit = rouToAmount(totals.totalCredit, WALLET_CURRENCY.code);
    r.lastEntryAt = later(r.lastEntryAt, totals.lastEntryAt);
  }
  return [...rows.values()];
}

/** Ledger filters with nothing filtered, for the given tab. */
export function emptyTransactionFilters(account: AgentLedgerAccount): AgentTransactionFilters {
  return { account, app: '', direction: '', from: '', to: '' };
}

/** "TYPE · id" when the entry carries a business reference, otherwise the journal id. */
export function referenceText(row: EntryView): string {
  if (row.referenceType || row.referenceId) {
    return [row.referenceType, row.referenceId].filter((v): v is string => !!v).join(' · ');
  }
  return row.journalId || EMPTY_VALUE;
}

/**
 * Splits a total into {@code count} amounts that add up to it exactly: every person gets the same whole number of
 * minor units (cents) and the few left over go one each to the first people. Empty when the total is not a positive
 * amount or there is nobody to share with.
 */
export function splitEqually(total: RouAmountLike, count: number): string[] {
  const minor = toMinorUnits(total);
  if (minor === null || minor <= 0n || !Number.isInteger(count) || count <= 0) return [];
  const people = BigInt(count);
  const base = minor / people;
  const remainder = Number(minor % people);
  return Array.from({ length: count }, (_, index) => fromMinorUnits(base + (index < remainder ? 1n : 0n)));
}

/**
 * The apps an agent screen may offer: the ones registered in the wallet (onboarded through "Add app"; the server already
 * keeps only enabled apps that may issue credits) that the agent is granted. Ungranted, blank or duplicate entries are
 * dropped, so no default or unregistered app can ever appear in a list.
 */
export function onboardedGrantedApps(registered: readonly AgentApp[] | null | undefined): AgentApp[] {
  const seen = new Set<string>();
  return (registered ?? []).filter((app) => {
    if (!app?.granted || !app.appCode || seen.has(app.appCode)) return false;
    seen.add(app.appCode);
    return true;
  });
}
