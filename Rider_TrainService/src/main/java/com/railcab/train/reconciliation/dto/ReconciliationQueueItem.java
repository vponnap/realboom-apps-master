package com.railcab.train.reconciliation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One row of the reconciliation queue.
 *
 * @param bookingId            booking id
 * @param clientTxnId          booking reference
 * @param pnr                  PNR, if any
 * @param irctcStatus          IRCTC status
 * @param reconciliationStatus PENDING, COMPLETED or MANUAL_REVIEW
 * @param attemptsCount        attempts so far
 * @param lastCheckedAt        last attempt (ISO-8601), if any
 * @param nextCheckAt          next attempt (ISO-8601), if any
 * @param notes                reconciliation notes
 * @param createdAt            booking creation time
 * @param refundFlaggedAt      when the booking was flagged for refund, if it was
 */
@Schema(description = "One row of the reconciliation queue.")
public record ReconciliationQueueItem(Long bookingId, String clientTxnId, String pnr, String irctcStatus,
                                      String reconciliationStatus, int attemptsCount, String lastCheckedAt,
                                      String nextCheckAt, String notes, String createdAt, String refundFlaggedAt) {
}
