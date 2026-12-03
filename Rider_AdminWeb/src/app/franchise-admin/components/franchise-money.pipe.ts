import { LOCALE_ID, Pipe, PipeTransform, inject } from '@angular/core';
import { RouAmountLike } from 'rou-shared-lib';
import { formatMoney } from '../franchise-admin.helpers';

/**
 * Shows an amount the API sent (`{ code, value }`, in its own currency) with two decimals. During the rollout a legacy bare number is
 * shown in {@code currency} when one is given. Display only: nothing is computed.
 */
@Pipe({ name: 'franchiseMoney', standalone: false })
export class FranchiseMoneyPipe implements PipeTransform {
  private readonly locale = inject(LOCALE_ID);

  transform(amount: RouAmountLike, currency?: string | null): string {
    return formatMoney(amount, currency, this.locale);
  }
}
