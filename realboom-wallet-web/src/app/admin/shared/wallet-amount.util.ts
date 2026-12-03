import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';
import { RouAmount, RouAmountLike, rouAmount, rouAmountCode, rouAmountOrNull, rouAmountValue, rouRoundAmount } from 'rou-shared-lib';
import { WALLET_CURRENCY } from '../../shared/constants/currency.constants';
import { WALLET_AMOUNT_PATTERN, WALLET_DAY_END, WALLET_DAY_START, WALLET_PERCENT_MAX } from './wallet.constants';

/**
 * Amount helpers. The wallet API sends and takes amounts as `{ code, value }` (money stage 3); during the rollout an amount
 * may still arrive as a legacy decimal string or number, which every reader here tolerates. What a person types stays text
 * and is validated as text; sums are done in integer cents with BigInt, so no rounding can creep in.
 */

/** True when `text` is a well-formed, unsigned amount with at most 2 decimals. */
export function isAmountText(text: string | null | undefined): boolean {
  return WALLET_AMOUNT_PATTERN.test((text ?? '').trim());
}

/**
 * True when the amount is greater than zero. Typed text must also be well formed (unsigned, at most 2 decimals); an amount
 * from the API (`{ code, value }` or a legacy number) only has to be positive.
 */
export function isPositiveAmount(amount: RouAmountLike): boolean {
  if (amount !== null && amount !== undefined && typeof amount !== 'string') {
    return (rouAmountValue(amount) ?? 0) > 0;
  }
  const value = (amount ?? '').trim();
  return isAmountText(value) && /[1-9]/.test(value);
}

/** "12" -> "12.00", "0012.5" -> "12.50". Assumes {@link isAmountText}. */
export function normalizeAmount(text: string): string {
  const [rawInt, rawFrac = ''] = text.trim().split('.');
  const int = rawInt.replace(/^0+(?=\d)/, '');
  return `${int}.${rawFrac.padEnd(2, '0')}`;
}

/**
 * An amount -> integer cents. `{ code, value }` or a number is rounded half up to cents; text ("-12.30", "5", "7.1") is read
 * exactly. Malformed or missing input counts as zero.
 */
export function toCents(amount: RouAmountLike): bigint {
  if (amount !== null && amount !== undefined && typeof amount !== 'string') {
    const value = rouAmountValue(amount);
    return value === null ? 0n : BigInt(Math.round(rouRoundAmount(value, 2) * 100));
  }
  const match = /^(-)?(\d+)(?:\.(\d{1,2}))?$/.exec((amount ?? '').trim());
  if (!match) return 0n;
  const cents = BigInt(match[2]) * 100n + BigInt((match[3] ?? '').padEnd(2, '0') || '0');
  return match[1] ? -cents : cents;
}

/** Integer cents -> "1234.56" (with a leading "-" when negative). */
export function fromCents(cents: bigint): string {
  const negative = cents < 0n;
  const abs = negative ? -cents : cents;
  const frac = (abs % 100n).toString().padStart(2, '0');
  return `${negative ? '-' : ''}${(abs / 100n).toString()}.${frac}`;
}

/**
 * Exact sum of amounts (`{ code, value }`, legacy numbers or decimal text) as `{ code, value }`. The currency is that of the
 * first amount naming one, else the wallet's.
 */
export function sumAmounts(amounts: readonly RouAmountLike[]): RouAmount {
  const cents = amounts.reduce<bigint>((acc, a) => acc + toCents(a), 0n);
  const code = amounts.map((a) => rouAmountCode(a)).find((c) => !!c) ?? WALLET_CURRENCY.code;
  return rouAmount(Number(fromCents(cents)), code);
}

/**
 * A typed amount for a request body: `{ code, value }` in the wallet currency, or null when the text is blank, not a number
 * or negative (an API never gets `{ code, value: null }`). The screen's own validator decides the allowed format first.
 */
export function requestAmount(text: string | null | undefined): RouAmount | null {
  const value = rouAmountValue((text ?? '').trim());
  return value !== null && value >= 0 ? rouAmountOrNull(value, WALLET_CURRENCY.code) : null;
}

/** An amount from the API as text for an amount field (`{ code: 'INR', value: 12.5 }` -> "12.50"); '' when there is none. */
export function amountToText(amount: RouAmountLike): string {
  const value = rouAmountValue(amount);
  return value === null ? '' : rouRoundAmount(value, 2).toFixed(2);
}

/** True when the amount is 100 or less (for PERCENT rates). Assumes {@link isAmountText}. */
export function isAtMostPercentMax(text: string): boolean {
  return toCents(text) <= BigInt(WALLET_PERCENT_MAX) * 100n;
}

/** Form validator: required well-formed amount; `positive` also rejects zero. Errors: `amount`, `positive`. */
export function amountValidator(positive: boolean): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = String(control.value ?? '').trim();
    if (!value) return null;
    if (!isAmountText(value)) return { amount: true };
    return positive && !isPositiveAmount(value) ? { positive: true } : null;
  };
}

/** yyyy-MM-dd -> start/end of that day in UTC; blank stays undefined. */
export function dayStart(day: string | null | undefined): string | undefined {
  return day ? `${day}${WALLET_DAY_START}` : undefined;
}

export function dayEnd(day: string | null | undefined): string | undefined {
  return day ? `${day}${WALLET_DAY_END}` : undefined;
}

/** ISO instant -> yyyy-MM-dd (UTC) for a date input. */
export function isoToDay(iso: string | null | undefined): string {
  return iso ? iso.slice(0, 10) : '';
}

/** Form-group validator: `to` (yyyy-MM-dd) must not be before `from`. Error: `dateOrder`. */
export function dateOrderValidator(fromKey: string, toKey: string): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    const from = String(group.get(fromKey)?.value ?? '');
    const to = String(group.get(toKey)?.value ?? '');
    return from && to && to < from ? { dateOrder: true } : null;
  };
}
