package com.railcab.train.admin.dashboard;

/** Tunables of the admin dashboard. */
public final class AdminDashboardConstants {

    /** Bookings shown in "recent activity". */
    public static final int RECENT_ACTIVITY_SIZE = 5;
    /** Upper bound when counting cancelled bookings still awaiting refund. */
    public static final int PENDING_TDR_COUNT_CAP = 1000;
    /** Default time zone of "today" (India); override with railcab.train.admin.zone. */
    public static final String DEFAULT_ZONE = "Asia/Kolkata";
    /** Local payment status counted as a refund. */
    public static final String REFUNDED_PAYMENT_STATUS = "REFUNDED";

    private AdminDashboardConstants() {
    }
}
