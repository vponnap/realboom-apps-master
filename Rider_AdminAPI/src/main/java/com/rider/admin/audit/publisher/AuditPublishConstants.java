package com.rider.admin.audit.publisher;

import java.util.regex.Pattern;

/** Fixed values of the domain-audit publisher (contract of Rider_AuditService's internal ingest). */
public final class AuditPublishConstants {

    private AuditPublishConstants() {
    }

    /** Ingest endpoint of Rider_AuditService (service-token only, never routed by the gateway). */
    public static final String INGEST_PATH = "/api/v1/audit/internal/events";
    public static final String SOURCE_SERVICE = "rider-admin-api";
    public static final String EVENT_TYPE_DOMAIN = "DOMAIN";
    public static final String FEATURE = "rider-admin";
    public static final String APP_CHANNEL = "ADMIN_WEB";
    public static final String OUTCOME_SUCCESS = "SUCCESS";
    public static final String OUTCOME_FAILURE = "FAILURE";

    /** Seconds between two sweeps that remove outbox rows past retention. */
    public static final long RETENTION_SWEEP_SECONDS = 3_600;

    public static final String MASK = "***";
    public static final int MAX_STRING_LENGTH = 2_000;
    public static final int MAX_DEPTH = 5;
    public static final int MAX_LIST_ITEMS = 100;
    public static final int MAX_SUBJECT_TYPE = 40;
    public static final int MAX_REASON = 60;

    /** Keys whose values are credentials or secrets. */
    public static final Pattern SECRET_KEY = Pattern.compile(
            "(?i).*(password|passwd|secret|token|authorization|cookie|api[-_]?key|otp|pin|cvv|card|signature).*");
    public static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    public static final Pattern PHONE = Pattern.compile("(?<!\\d)\\+?\\d[\\d\\s-]{8,13}\\d(?!\\d)");
    public static final Pattern SUBJECT_ID_OK = Pattern.compile("[A-Za-z0-9_.:-]{1,128}");
}
