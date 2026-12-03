package com.railcab.train.refund;

import java.util.Set;

/** Status codes and tunables of the refund engine. */
public final class RefundConstants {

    /** No refund was ever started for the booking. */
    public static final String STATUS_NONE = "NONE";
    /** Flagged for refund (by reconciliation) but not started. */
    public static final String STATUS_PENDING = "PENDING";
    /** Marker committed; the gateway call is in flight or accepted but not yet settled. */
    public static final String STATUS_PROCESSING = "PROCESSING";
    /** The gateway settled the refund. */
    public static final String STATUS_REFUNDED = "REFUNDED";
    /** The gateway refused or could not be reached; retryable with the same reference. */
    public static final String STATUS_FAILED = "FAILED";

    /** Refund states from which a new refund may be started. */
    public static final Set<String> STARTABLE_STATUSES = Set.of(STATUS_NONE, STATUS_PENDING, STATUS_FAILED);

    /** Local payment status of a captured payment. */
    public static final String PAYMENT_PAID = "PAID";
    /** Local payment status once the money is fully back with the customer. */
    public static final String PAYMENT_REFUNDED = "REFUNDED";

    /** IRCTC status of a booking that never produced a ticket. */
    public static final String IRCTC_FAILED = "FAILED";
    /** IRCTC status of a fully cancelled booking. */
    public static final String IRCTC_CANCELLED = "CANCELLED";

    /** Gateway refund status meaning the money moved. */
    public static final String GATEWAY_PROCESSED = "processed";
    /** Gateway refund status meaning the refund failed. */
    public static final String GATEWAY_FAILED = "failed";

    /** Prefix of every refund reference sent to the gateway. */
    public static final String REFERENCE_PREFIX = "RF-";

    /** Attempts to record a gateway result when a concurrent update wins the optimistic lock. */
    public static final int FINALIZE_ATTEMPTS = 3;

    /** Maximum processing refunds examined by one bulk sync. */
    public static final int SYNC_BATCH_SIZE = 100;

    /** Actor name used when no person triggered the refund. */
    public static final String SYSTEM_ACTOR = "system";

    private RefundConstants() {
    }
}
