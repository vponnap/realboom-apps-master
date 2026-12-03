package com.railcab.train.reconciliation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of reconciling one booking.
 *
 * @param bookingId            booking id
 * @param result               CONFIRMED, FAILED, STILL_PENDING, MANUAL_REVIEW, ALREADY_SETTLED, NOT_FOUND or CONFLICT
 * @param status               the booking's IRCTC status afterwards
 * @param reconciliationStatus the booking's reconciliation status afterwards
 * @param notes                short explanation
 */
@Schema(description = "Result of reconciling one booking.")
public record ReconciliationOutcome(Long bookingId, String result, String status, String reconciliationStatus, String notes) {
}
