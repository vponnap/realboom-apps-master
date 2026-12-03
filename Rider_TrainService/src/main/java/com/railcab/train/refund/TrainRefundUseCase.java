package com.railcab.train.refund;

import java.math.BigDecimal;

/**
 * Money going back to the customer. Every method is idempotent and safe to call twice: a refund is
 * recorded on the booking under a unique {@code refund_reference} before the gateway is called, and the
 * gateway call itself is idempotent on that reference, so a retry or a double click can never pay twice.
 *
 * <p>Implemented by the admin/refund feature; called by admin controllers and by reconciliation (which
 * refunds bookings that IRCTC confirmed as failed after the customer's payment was captured).
 */
public interface TrainRefundUseCase {

    /**
     * Refunds the whole paid amount of a booking that never produced a ticket (IRCTC status FAILED,
     * payment captured).
     *
     * @param actor     admin user id, or {@code "system"} for the automatic path
     * @param automatic true when triggered by reconciliation rather than a person
     */
    RefundOutcome refundUnticketedBooking(Long bookingId, String actor, boolean automatic);

    /**
     * Refunds the IRCTC-computed refund of a cancelled ticket, minus anything already refunded.
     *
     * @param cancellationId id of the {@code train_cancellations} row
     */
    RefundOutcome refundCancellation(Long cancellationId, String actor);

    /** Result of a refund request. */
    record RefundOutcome(Long bookingId, Status status, BigDecimal amount, String refundId, String message) {
    }

    /** How a refund request ended. */
    enum Status {
        /** Gateway accepted and the refund is complete. */
        REFUNDED,
        /** Gateway accepted; completion will be confirmed later. */
        PROCESSING,
        /** Nothing to do: this amount was refunded already. */
        ALREADY_REFUNDED,
        /** The booking or cancellation is not in a refundable state. */
        NOT_ELIGIBLE,
        /** The gateway refused or was unreachable; safe to retry. */
        FAILED
    }
}
