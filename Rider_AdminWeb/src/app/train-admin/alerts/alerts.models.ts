import { RouAmount } from 'rou-shared-lib';
/** Row of GET /train/admin/alerts. The text is not sent; the screen translates {@link TrainAlert.type}. */
export interface TrainAlert {
  id: string;
  severity: string;
  type: string;
  bookingId: number;
  clientTxnId: string | null;
  pnr: string | null;
  amount: RouAmount | null;
  occurredAt: string | null;
}
