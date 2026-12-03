package com.railcab.train.booking.repository.mongo;

import java.util.List;

/**
 * Upper-case status groups used by the MongoDB booking queries; the same groups as the SQL adapter's
 * {@code BookingStatusGroups}. Stored status values are upper case, so they are compared directly.
 */
final class BookingStatusSets {

    /** IRCTC statuses that mean the ticket was confirmed. */
    static final List<String> CONFIRMED = List.of("CNF", "CONFIRMED", "BOOKED", "SUCCESS");

    /** IRCTC statuses that mean the booking failed. */
    static final List<String> FAILED = List.of("FAILED", "ERROR");

    /** IRCTC statuses that mean the ticket was fully or partially cancelled. */
    static final List<String> CANCELLED = List.of("CANCELLED", "PARTIALLY_CANCELLED");

    /** Statuses that are final for the dashboard "pending" count. */
    static final List<String> SETTLED = List.of("CONFIRMED", "CNF", "BOOKED", "FAILED", "ERROR",
            "CANCELLED", "PARTIALLY_CANCELLED", "SUCCESS");

    /** Refund states that are still open for the "flagged for refund" queue. */
    static final List<String> REFUND_OPEN = List.of("NONE", "PENDING", "FAILED");

    private BookingStatusSets() {
    }
}
