package com.railcab.train.booking.repository;

/**
 * Status groups shared by the booking queries, kept here so JPQL fragments are not duplicated.
 * Each constant is a JPQL {@code in (...)} list; callers compare against {@code upper(column)}.
 */
final class BookingStatusGroups {

    /** IRCTC statuses that mean the ticket was confirmed. */
    static final String CONFIRMED = "('CNF','CONFIRMED','BOOKED','SUCCESS')";

    /** IRCTC statuses that mean the booking failed. */
    static final String FAILED = "('FAILED','ERROR')";

    /** IRCTC statuses that mean the ticket was fully or partially cancelled. */
    static final String CANCELLED = "('CANCELLED','PARTIALLY_CANCELLED')";

    /** Statuses that are final for the dashboard "pending" count. */
    static final String SETTLED = "('CONFIRMED','CNF','BOOKED','FAILED','ERROR','CANCELLED','PARTIALLY_CANCELLED','SUCCESS')";

    private BookingStatusGroups() {
    }
}
