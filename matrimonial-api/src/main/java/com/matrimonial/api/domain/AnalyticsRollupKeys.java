package com.matrimonial.api.domain;

/** Fixed key values of the daily rollup, so a key column is never NULL. */
public final class AnalyticsRollupKeys {

    /** Franchise key of an owner that has no franchise. */
    public static final String NO_FRANCHISE = "~none";
    /** Tenant key of rows only the unrestricted view counts: messages, and rows whose owner no longer exists. */
    public static final String EVERYONE_ONLY = "~everyone";

    private AnalyticsRollupKeys() {
    }
}
