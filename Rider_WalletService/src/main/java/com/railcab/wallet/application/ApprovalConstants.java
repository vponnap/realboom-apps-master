package com.railcab.wallet.application;

/**
 * Fixed values of maker-checker approval (Workflow change requests): subject type, callback path, posting key prefix, the
 * signed actions and the field names of the stored request. The field names and actions are part of the signed payload and
 * of requests already stored by the approval process, so they never change.
 */
public final class ApprovalConstants {

    private ApprovalConstants() {
    }

    public static final String SUBJECT_TYPE = "WALLET_MONEY_MOVEMENT";
    /** Path the approval process calls back on (appended to the configured callback base URL). */
    public static final String APPLY_PATH = "/api/v1/wallet/internal/change-requests/apply";
    /** Prefix of the posting key; the rest is the signed request key. */
    public static final String KEY_PREFIX = "cr-";
    /** Initiator recorded on postings made by the approval callback. */
    public static final String SERVICE_USER = "SERVICE:workflow";
    /** Approver recorded when the callback names none. */
    public static final String UNKNOWN_APPROVER = "unknown";
    /** Trailing slashes stripped from the configured callback base URL. */
    public static final String TRAILING_SLASHES = "/+$";
    /** Signature algorithm of the stored request. */
    public static final String HMAC_ALGORITHM = "HmacSHA256";

    // ---- signed actions ----
    public static final String ACTION_GRANT = "GRANT";
    public static final String ACTION_FLOAT_TOPUP = "FLOAT_TOPUP";
    public static final String ACTION_ADJUSTMENT = "ADJUSTMENT";

    // ---- stored request fields ----
    public static final String FIELD_ACTION = "action";
    public static final String FIELD_TENANT_ID = "tenantId";
    public static final String FIELD_SUBJECT = "subject";
    public static final String FIELD_AMOUNT = "amount";
    public static final String FIELD_APP_CODE = "appCode";
    public static final String FIELD_REASON = "reason";
    public static final String FIELD_REQUESTED_BY = "requestedBy";
    public static final String FIELD_REQUEST_KEY = "requestKey";
    public static final String FIELD_SIGNATURE = "signature";
    public static final String FIELD_POSTED = "posted";
    public static final String FIELD_USER_ID = "userId";
    public static final String FIELD_AGENT_USER_ID = "agentUserId";
    public static final String FIELD_ACCOUNT_ID = "accountId";
    public static final String FIELD_DIRECTION = "direction";

    // ---- callback fields ----
    public static final String FIELD_CHANGE_REQUEST_ID = "changeRequestId";
    public static final String FIELD_AFTER = "after";
    public static final String FIELD_APPROVED_BY = "approvedBy";
}
