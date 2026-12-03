import { RouAmountLike, rouAmountCode, rouAmountValue, rouFormatAmount, rouMoneyText } from 'rou-shared-lib';
import { MONEY_EMPTY, WALLET_CURRENCY } from '../constants/currency.constants';

const AMOUNT_TEXT = /^(-)?(\d+)(?:\.(\d{1,2}))?$/;

/**
 * Formats an amount for display: currency symbol, locale digit grouping, the currency's decimals ("₹12,34,567.50").
 * A `{ code, value }` amount (or a bare number) goes through the shared money formatting in its own currency (the wallet's
 * when it names none). Legacy decimal text is formatted on the text, so no rounding or floating-point error can creep in.
 * Text that is not an amount is returned as it is, and an empty value shows a dash.
 */
export function formatMoney(value: RouAmountLike, withSymbol = true): string {
  if (value === null || value === undefined || value === '') return MONEY_EMPTY;
  if (typeof value !== 'string') {
    const amount = rouAmountValue(value);
    if (amount === null) return MONEY_EMPTY;
    const code = rouAmountCode(value, WALLET_CURRENCY.code);
    return withSymbol ? rouMoneyText(amount, code, WALLET_CURRENCY.locale) : rouFormatAmount(amount, code, WALLET_CURRENCY.locale);
  }
  const text = value.trim();
  const match = AMOUNT_TEXT.exec(text);
  if (!match) return value;
  const grouped = new Intl.NumberFormat(WALLET_CURRENCY.locale).format(BigInt(match[2]));
  const fraction = (match[3] ?? '').padEnd(2, '0');
  return `${match[1] ?? ''}${withSymbol ? WALLET_CURRENCY.symbol : ''}${grouped}.${fraction}`;
}

/**
 * What a person types into an amount field, cleaned: only digits and one decimal point, at most two decimals (so a pasted
 * "₹1,500.505" becomes "1500.50"). A comma is dropped as a thousands separator. Never rounds: extra decimals are cut.
 */
export function sanitizeAmountText(raw: string | null | undefined): string {
  const kept = (raw ?? '').replace(/[^\d.]/g, '');
  const dot = kept.indexOf('.');
  if (dot < 0) return kept;
  return kept.slice(0, dot + 1) + kept.slice(dot + 1).replace(/\./g, '').slice(0, 2);
}

/** "500" -> "500.00", "500.5" -> "500.50", "500." -> "500.00"; text that is not an amount (or is empty) is returned as it is. */
export function padAmountText(text: string): string {
  const match = /^(\d+)(?:\.(\d{0,2}))?$/.exec(text);
  return match ? `${match[1]}.${(match[2] ?? '').padEnd(2, '0')}` : text;
}
