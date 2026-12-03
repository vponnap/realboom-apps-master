package com.matrimonial.api.domain;

import java.util.List;

/**
 * The series of the ops time-series chart that are precomputed per day. The key is the series key of the API response and the
 * metric name stored in the daily rollup; both must stay stable.
 */
public enum AnalyticsMetric {
    SIGNUPS("signups", false),
    PROFILES_CREATED("profilesCreated", false),
    INTERESTS_SENT("interestsSent", false),
    MUTUAL_MATCHES("mutualMatches", false),
    REPORTS_RAISED("reportsRaised", false),
    PROFILES_APPROVED("profilesApproved", false),
    PROFILES_REJECTED("profilesRejected", false),
    MESSAGES_SENT("messagesSent", false),
    REVENUE_GROSS("revenueGross", true),
    PAYMENTS_FAILED("paymentsFailed", false),
    REFUNDS("refunds", true);

    /** The metrics in the order the time-series response lists them. */
    public static final List<AnalyticsMetric> ALL = List.of(values());

    private final String key;
    private final boolean money;

    AnalyticsMetric(String key, boolean money) {
        this.key = key;
        this.money = money;
    }

    public String key() {
        return key;
    }

    public boolean money() {
        return money;
    }
}
