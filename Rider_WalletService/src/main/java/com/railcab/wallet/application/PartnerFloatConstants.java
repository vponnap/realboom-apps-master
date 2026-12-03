package com.railcab.wallet.application;

/** Fixed values of the partner float (prepaid float with an optional credit limit for partners and franchise agents). */
public final class PartnerFloatConstants {

    private PartnerFloatConstants() {
    }

    /** Audit action: an admin set or cleared the minimum-balance alert threshold. */
    public static final String ACTION_ALERT_THRESHOLD = "PARTNER_FLOAT_ALERT_THRESHOLD_SET";
    /** Audit key of the threshold value. */
    public static final String KEY_ALERT_THRESHOLD = "alertThreshold";
    /** Prefix of the notice key of a low-balance notice (followed by the journal id). */
    public static final String NOTICE_LOW_BALANCE = "low:";
    /** Prefix of the notice key of a limit-exceeded notice (followed by organization, user and idempotency key). */
    public static final String NOTICE_LIMIT_EXCEEDED = "limit:";
    /** Reason of a top-up requested by another service without one. */
    public static final String DEFAULT_TOP_UP_REASON = "Float top-up";
    /** Longest threshold or limit reason stored. */
    public static final int MAX_REASON = 500;
}
