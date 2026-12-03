package com.rider.admin.analytics;

import java.math.BigDecimal;

/** Fixed values used by the admin analytics. */
public final class AnalyticsConstants {

    private AnalyticsConstants() {
    }

    /** Platform commission as a share of the gross fare (a rate applied to money, so a decimal, not a double). */
    public static final BigDecimal COMMISSION_RATE = new BigDecimal("0.15");

    /** GST charged on the platform commission. */
    public static final BigDecimal GST_RATE = new BigDecimal("0.18");

    /** Share of the gross fare left after the platform commission (1 - COMMISSION_RATE). */
    public static final BigDecimal NET_SHARE = BigDecimal.ONE.subtract(COMMISSION_RATE);

    /** Drivers read from Dispatch to build the leaderboard. */
    public static final int LEADERBOARD_SOURCE_SIZE = 100;

    /** Admin UI ride statuses (RideServiceClient.toUiStatus, upper-cased) the dashboard counts by. */
    public static final String UI_COMPLETED = "COMPLETED";
    public static final String UI_CANCELLED = "CANCELLED";
    public static final String UI_IN_PROGRESS = "IN_PROGRESS";
    public static final String UI_PENDING = "PENDING";
    public static final String UI_SCHEDULED = "SCHEDULED";

    /** cancelledBy values the status breakdown splits cancellations by (compared ignoring case). */
    public static final String CANCELLED_BY_CUSTOMER = "CUSTOMER";
    public static final String CANCELLED_BY_DRIVER = "DRIVER";

    /** Group-by over every value of a field (DocumentStore.countBy). */
    public static final int ALL_GROUPS = -1;
}
