import { Injectable, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { TrainBooking } from '../bookings/bookings.models';
import { formatTrainMoney } from '../bookings/bookings.service';
import { REFUND_CONFIRM_KEYS, REFUND_RESULT_LABEL_KEYS } from './refunds.constants';
import { RefundActionMode, RefundActionResult } from './refunds.models';
import { TrainRefundsService } from './refunds.service';

/** Outcome text of a manual refund: the server message when sent, else the translated status. */
export interface RefundOutcomeText {
  text: string;
  /** `ALREADY_REFUNDED` is a normal answer (the call is idempotent): show it as info. */
  info: boolean;
}

/** Refund helpers (confirmation texts, call) shared by the refunds and stuck-payments screens. */
@Injectable({ providedIn: 'root' })
export class RefundActionsService {
  private readonly refunds = inject(TrainRefundsService);
  private readonly translate = inject(TranslateService);

  /** Translated title and message of the inline refund confirmation. */
  confirmText(row: TrainBooking, mode: RefundActionMode): { title: string; message: string } {
    const keys = REFUND_CONFIRM_KEYS[mode];
    const params = { amount: formatTrainMoney(row.refundAmount ?? row.amount), pnr: row.pnr ?? row.id, user: row.userName ?? '' };
    return { title: this.translate.instant(keys.title, params), message: this.translate.instant(keys.message, params) };
  }

  /** Refunds after the user confirmed inline. */
  execute(row: TrainBooking, mode: RefundActionMode): Observable<RefundActionResult> {
    return mode === 'payment' ? this.refunds.refundPayment(row.id) : this.refunds.refundCancellation(row.id);
  }

  describe(result: RefundActionResult): RefundOutcomeText {
    const key = REFUND_RESULT_LABEL_KEYS[result.status];
    const text = result.message || (key ? this.translate.instant(key) : result.status);
    return { text, info: result.status === 'ALREADY_REFUNDED' };
  }

  /** Shared with the table: refunded rows cannot be refunded again. */
  canRefund(row: TrainBooking): boolean {
    return row.refundStatus !== 'REFUNDED';
  }

  amountText(row: TrainBooking): string {
    return formatTrainMoney(row.refundAmount ?? row.amount);
  }

}
