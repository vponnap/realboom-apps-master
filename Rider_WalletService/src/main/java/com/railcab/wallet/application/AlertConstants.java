package com.railcab.wallet.application;

import java.time.Duration;

/** Fixed values of the alert scan. */
public final class AlertConstants {

    private AlertConstants() {
    }

    /** Lease name of the scan job. */
    public static final String LOCK_ALERT_SCAN = "wallet-alert-scan";
    /** Most alerts one rule raises in a single scan. */
    public static final int MAX_PER_RULE = 50;
    /** Most alerts shown on the screen. */
    public static final int LIST_LIMIT = 200;
    /** Most addresses an organization can list. */
    public static final int MAX_RECIPIENTS = 10;
    /** How far back the first scan of large postings looks. */
    public static final Duration FIRST_LARGE_LOOKBACK = Duration.ofHours(1);
    /** How far back a failed ledger check still counts. */
    public static final Duration FAILED_CHECK_WINDOW = Duration.ofDays(2);
    /** NMS event that carries an alert. */
    public static final String NMS_EVENT = "WALLET_ALERT";
    /** Source service stamped on the notification. */
    public static final String SOURCE_SERVICE = "rider-wallet";
    /** Longest alert message stored. */
    public static final int MAX_MESSAGE = 500;
    /** Longest recipient e-mail address accepted (RFC 5321 path limit). */
    public static final int MAX_EMAIL_LENGTH = 254;

    // ---- de-duplication key prefixes (one alert per key) ----
    public static final String DEDUPE_LOW_FLOAT = "LOW_FLOAT:";
    public static final String DEDUPE_LARGE_TRANSFER = "LARGE:";
    public static final String DEDUPE_RECONCILIATION = "RECON:";
    public static final String DEDUPE_EVENTS = "EVENTS:";
    /** Stale settlement: one alert per organization, app and day while sales wait for their money too long. */
    public static final String DEDUPE_STALE_SETTLEMENT = "STALE_SETTLEMENT:";
    /** Most organization/app groups one stale-settlement report looks at. */
    public static final int MAX_STALE_GROUPS = 500;
    public static final String DEDUPE_SEPARATOR = ":";
}
