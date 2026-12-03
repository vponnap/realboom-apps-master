package com.railcab.train.refund;

import com.railcab.train.refund.TrainRefundUseCase.RefundOutcome;

/**
 * Settles refunds that were accepted by the gateway but not yet confirmed, or whose result could not be
 * recorded (for example after a crash between the gateway call and the database update).
 */
public interface RefundSyncUseCase {

    /**
     * Re-asks the gateway about a booking whose refund is {@code PROCESSING}. The gateway call is
     * idempotent on the stored refund reference, so it returns the existing refund (or creates it when
     * the first attempt never reached the gateway) and never pays twice.
     *
     * @param bookingId the booking
     * @param actor     admin user id or {@code "system"}
     * @return the outcome; {@code NOT_ELIGIBLE} when no refund is in progress
     */
    RefundOutcome syncProcessingRefund(Long bookingId, String actor);

    /**
     * Syncs every booking currently in {@code PROCESSING} (bounded batch).
     *
     * @param actor admin user id or {@code "system"}
     * @return number of bookings whose refund reached a final state in this run
     */
    int syncAllProcessing(String actor);
}
