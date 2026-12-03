/**
 * How money is shown on every wallet screen. Change these three values to change the currency of the whole wallet UI; amounts
 * themselves are exact decimal strings from the service and are never converted.
 */
export const WALLET_CURRENCY = {
  /** ISO 4217 code. */
  code: 'INR',
  /** Symbol shown in front of an amount and in amount fields. */
  symbol: '₹',
  /** Locale that decides the digit grouping (en-IN groups as 12,34,567.50). */
  locale: 'en-IN',
} as const;

/** Shown where there is no amount. */
export const MONEY_EMPTY = '—';
