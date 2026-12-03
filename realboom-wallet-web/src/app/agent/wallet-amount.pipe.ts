import { Pipe, PipeTransform } from '@angular/core';
import { RouAmountLike } from 'rou-shared-lib';
import { formatAmount } from './agent-wallet.utils';

/** `{{ amount | walletAmount }}` -> "12,34,567.50": grouped, the currency's decimals, no symbol (`{ code, value }` or legacy text). */
@Pipe({ name: 'walletAmount', standalone: false })
export class WalletAmountPipe implements PipeTransform {
  transform(value: RouAmountLike): string {
    return formatAmount(value);
  }
}
