package com.matrimonial.api.service.ops;

/** Fixed values of the operations analytics. */
public final class OpsConstants {

    /**
     * Currency every revenue figure is reported in. Every plan and pack in this platform is priced in one currency, so the
     * money figures are summed without grouping. If multi-currency pricing ever lands, these totals become meaningless and
     * must be grouped per currency rather than quietly added together.
     */
    public static final String REPORTING_CURRENCY = "INR";

    /** How long a computed organization scope / analytics snapshot is reused. */
    public static final long ANALYTICS_CACHE_MILLIS = 60_000L;
    /** Joins an organization and its franchise ids in an analytics cache key. */
    public static final String ANALYTICS_KEY_SEPARATOR = "|";

    /** Longest date range a range report may cover. */
    public static final int MAX_RANGE_DAYS = 366;
    /** Cities listed in the range report's top-cities breakdown. */
    public static final int TOP_CITIES = 12;
    /** Most decided items sampled to compute review SLA figures. */
    public static final int SLA_SAMPLE_LIMIT = 500;

    private OpsConstants() {
    }
}
