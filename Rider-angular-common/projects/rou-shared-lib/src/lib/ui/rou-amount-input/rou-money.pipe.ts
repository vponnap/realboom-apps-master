import { LOCALE_ID, Pipe, PipeTransform, inject } from '@angular/core';
import { ROU_AMOUNT_DEFAULT_CURRENCY, ROU_AMOUNT_FALLBACK_CURRENCY } from './rou-amount-input.constants';
import { RouAmount, rouMoneyText, rouNormalizeCurrency } from './rou-amount.util';
import { rouReadSetting } from '../rou-app-setting';

/**
 * Shows an amount with its currency's symbol and decimal places, in the app's locale: `{{ fee | rouMoney }}` for a
 * `{ code, value }` amount, or `{{ total | rouMoney: 'INR' }}` for a bare number and its currency. The currency falls back to
 * ROU_AMOUNT_DEFAULT_CURRENCY, then INR. Empty when there is no value, or `{{ x | rouMoney: code : '—' }}` for a placeholder.
 */
@Pipe({ name: 'rouMoney', standalone: false })
export class RouMoneyPipe implements PipeTransform {
  private readonly locale: string = inject(LOCALE_ID);
  private readonly appCurrencySetting = inject(ROU_AMOUNT_DEFAULT_CURRENCY, { optional: true });

  transform(amount: RouAmount | number | string | null | undefined, code?: string | null, empty = ''): string {
    const isAmount = amount !== null && typeof amount === 'object';
    const raw = isAmount ? (amount as RouAmount).value : (amount as number | string | null | undefined);
    const value = typeof raw === 'string' ? Number(raw) : raw;
    if (value === null || value === undefined || raw === '' || !Number.isFinite(value)) {
      return empty;
    }
    const currency = rouNormalizeCurrency(isAmount ? (amount as RouAmount).code : code) || rouNormalizeCurrency(code)
      || rouNormalizeCurrency(rouReadSetting(this.appCurrencySetting, ROU_AMOUNT_FALLBACK_CURRENCY)) || ROU_AMOUNT_FALLBACK_CURRENCY;
    return rouMoneyText(value, currency, this.locale);
  }
}
