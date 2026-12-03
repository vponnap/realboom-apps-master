import { Pipe, PipeTransform } from '@angular/core';
import { RouAmountLike } from 'rou-shared-lib';
import { WALLET_CURRENCY } from '../constants/currency.constants';
import { formatMoney } from '../utils/money.util';

/**
 * `{{ amount | walletMoney }}` -> "₹12,34,567.50": currency symbol, grouping and decimals. Takes a `{ code, value }` amount
 * (shown in its own currency) or legacy decimal text / a number (shown in WALLET_CURRENCY).
 */
@Pipe({ name: 'walletMoney', standalone: false })
export class WalletMoneyPipe implements PipeTransform {
  transform(value: RouAmountLike): string {
    return formatMoney(value);
  }
}

/** `{{ '' | walletCurrency }}` -> "₹" (or the ISO code with `'code'`): for the symbol shown beside amount fields. */
@Pipe({ name: 'walletCurrency', standalone: false })
export class WalletCurrencyPipe implements PipeTransform {
  transform(_value?: unknown, part: 'symbol' | 'code' = 'symbol'): string {
    return part === 'code' ? WALLET_CURRENCY.code : WALLET_CURRENCY.symbol;
  }
}
