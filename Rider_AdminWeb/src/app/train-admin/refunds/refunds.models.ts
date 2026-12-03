import { RouAmount } from 'rou-shared-lib';
import { TrainBooking } from '../bookings/bookings.models';

export type RefundActionStatus = 'REFUNDED' | 'PROCESSING' | 'ALREADY_REFUNDED';

/** `RefundActionResult` (refund of a booking without a ticket). */
export interface RefundActionResult {
  bookingId: number;
  razorpayRefundId: string | null;
  refundAmount: RouAmount | null;
  status: string;
  message: string | null;
}

/** `CancellationRefundActionResult` (refund of a cancelled ticket). */
export interface CancellationRefundResult extends RefundActionResult {
  totalRefunded: RouAmount | null;
}

export interface RefundsSyncResult {
  updated: number;
}

/** Filter of the refunds list; the server caps the answer at 200 rows. */
export interface RefundFilter {
  /** `''` = all, otherwise NONE, PENDING, PROCESSING, REFUNDED, FAILED. */
  refundStatus: string;
  flagged: boolean;
}

export type RefundActionMode = 'payment' | 'cancellation';

export type TrainBookingRow = TrainBooking;
