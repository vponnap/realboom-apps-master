import { formatDate } from '@angular/common';
import { RouAmountLike, rouAmountCode, rouAmountValue, rouFormatAmount, rouMoneyText } from 'rou-shared-lib';

import {
  CELL_DATE_FORMAT,
  CELL_DATE_TIME_FORMAT,
  CELL_LOCALE,
  CELL_TIMESTAMP_FORMAT,
  EMPTY_CELL,
} from '../constants/table-cell.constants';

/**
 * Text formatters for `rou-common-table` `render` functions. The shared table prints cells as
 * text (no pipes, no markup), so the pipes the old hand-written tables used live here instead.
 */

/** `null`, `undefined` and blank strings become the em-dash placeholder; everything else is stringified. */
export function cellText(value: string | number | null | undefined): string {
  return value === null || value === undefined || value === '' ? EMPTY_CELL : String(value);
}

/** Date-only ("Jan 5, 2026"). */
export function cellDate(iso: string | null | undefined): string {
  return iso ? formatDate(iso, CELL_DATE_FORMAT, CELL_LOCALE) : EMPTY_CELL;
}

/** Date with 12-hour time ("Jan 5, 2026, 3:20 PM"). */
export function cellDateTime(iso: string | null | undefined): string {
  return iso ? formatDate(iso, CELL_DATE_TIME_FORMAT, CELL_LOCALE) : EMPTY_CELL;
}

/** Compact 24-hour timestamp ("5 Jan 2026, 15:20") used on the payments console. */
export function cellTimestamp(iso: string | null | undefined): string {
  return iso ? formatDate(iso, CELL_TIMESTAMP_FORMAT, CELL_LOCALE) : EMPTY_CELL;
}

/**
 * An amount with its currency's symbol and decimal places ("₹3,500.00"). Takes the { code, value } object the APIs send, or a
 * legacy bare number / numeric text read in `fallbackCode`; the placeholder when there is no value.
 */
export function cellAmount(amount: RouAmountLike, fallbackCode?: string | null): string {
  return rouMoneyText(rouAmountValue(amount), rouAmountCode(amount, fallbackCode), CELL_LOCALE) || EMPTY_CELL;
}

/**
 * The `{{currency}}` and `{{amount}}` values of a translated sentence such as "Refund {{currency}} {{amount}}?": the code and
 * the value with the currency's decimal places ("INR", "1,500.00"); both '' when there is no value.
 */
export function amountTextParams(amount: RouAmountLike, fallbackCode?: string | null): { currency: string; amount: string } {
  const code = rouAmountCode(amount, fallbackCode);
  const text = rouFormatAmount(rouAmountValue(amount), code, CELL_LOCALE);
  return { currency: text ? code : '', amount: text };
}

/** Percentage with the sign appended, or the placeholder when the API had nothing to measure. */
export function cellPercent(value: number | null | undefined): string {
  return value === null || value === undefined ? EMPTY_CELL : `${value}%`;
}
