package com.railcab.config.metrics;

/** Meter names, tag names and tag values of the config-service business metrics. */
public final class MetricsConstants {

    private MetricsConstants() {
    }

    public static final String CHANGES_APPLIED = "config_changes_applied_total";
    public static final String CHANGES_REJECTED = "config_changes_rejected_total";
    public static final String CHANGES_STALE = "config_changes_stale_total";
    public static final String CHANGES_SUBMITTED_FOR_APPROVAL = "config_changes_submitted_for_approval_total";
    public static final String EVENTS_PUBLISHED = "config_events_published_total";
    public static final String EVENTS_PUBLISH_FAILURES = "config_events_publish_failures_total";

    public static final String TAG_RISK = "risk";
    public static final String TAG_ACTION = "action";
    public static final String TAG_REASON = "reason";

    /** Rejection reason: the change was malformed or invalid (400). */
    public static final String REASON_INVALID = "invalid";
    /** Rejection reason: the caller may not make the change, e.g. maker equals checker (403). */
    public static final String REASON_FORBIDDEN = "forbidden";
}
