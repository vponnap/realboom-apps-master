package com.railcab.train.admin.alert;

/** Fixed values of the admin alerts feed. */
public final class AlertConstants {

    /** Most rows read from each source query. */
    public static final int PER_SOURCE_LIMIT = 50;
    /** Most alerts returned in one response. */
    public static final int MAX_ALERTS = 200;

    /** Severity codes (also the keys the admin screen translates). */
    public static final String SEVERITY_CRITICAL = "critical";
    public static final String SEVERITY_WARNING = "warning";

    /** Alert type codes (also the keys the admin screen translates). */
    public static final String TYPE_RECONCILIATION_MANUAL_REVIEW = "RECONCILIATION_MANUAL_REVIEW";
    public static final String TYPE_PAYMENT_CAPTURED_BOOKING_FAILED = "PAYMENT_CAPTURED_BOOKING_FAILED";
    public static final String TYPE_REFUND_FAILED = "REFUND_FAILED";
    public static final String TYPE_REFUND_STUCK = "REFUND_STUCK";
    public static final String TYPE_REFUND_FLAGGED = "REFUND_FLAGGED";

    private AlertConstants() {
    }
}
