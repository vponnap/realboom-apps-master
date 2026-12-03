package com.railcab.wallet.adapter.in.web;

/** Paths, headers and validation patterns of the web adapter (docs/WALLET_API_CONTRACT.md). */
public final class WebConstants {

    private WebConstants() {
    }

    public static final String API_BASE = "/api/v1/wallet";
    public static final String ME_BASE = API_BASE + "/me";
    public static final String AGENT_BASE = API_BASE + "/agent";
    public static final String ADMIN_BASE = API_BASE + "/admin";
    public static final String INTERNAL_BASE = API_BASE + "/internal";
    /** The caller's own partner float (a partner or franchise agent). */
    public static final String FLOAT_BASE = API_BASE + "/float";
    /** Admin view of any partner float. */
    public static final String ADMIN_PARTNER_FLOATS = ADMIN_BASE + "/partner-floats";
    /** Admin list of floats below their alert threshold. */
    public static final String ADMIN_PARTNER_FLOAT_ALERTS = ADMIN_BASE + "/partner-float-alerts";
    /** Partner float postings requested by other services. */
    public static final String INTERNAL_PARTNER_FLOATS = INTERNAL_BASE + "/partner-floats";
    /** Agent and franchise earnings read by Rider_FranchiseService ("my earnings", payouts), service token only. */
    public static final String INTERNAL_EARNINGS = INTERNAL_BASE + "/earnings";
    /** The {@code state} values of the earnings entries read: the payable account or its pending twin. */
    public static final String EARNINGS_STATE_AVAILABLE = "AVAILABLE";
    public static final String EARNINGS_STATE_PENDING = "PENDING";

    /** Application-readiness facts, under {@link #INTERNAL_BASE} (docs/APPLICATION_READINESS.md). */
    public static final String READINESS_PATH = "/readiness";
    public static final String READINESS_APPLICATION_PARAM = "applicationCode";
    public static final String READINESS_TENANT_PARAM = "tenantId";
    /** Longest application code accepted by the readiness endpoint. */
    public static final int MAX_READINESS_CODE = 64;

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    /** Calling app of a customer request; only defaults the {@code app} filter (design section 7.1). */
    public static final String APPLICATION_CODE_HEADER = "X-Application-Code";
    /** Scheme prefix of the {@code Authorization} header value, stripped to forward the caller's own token. */
    public static final String BEARER_PREFIX = "Bearer ";

    public static final String DEFAULT_PAGE = "0";
    public static final String DEFAULT_SIZE = "20";

    /** Answer for an amount whose code is not an ISO 4217 currency. */
    public static final String AMOUNT_UNKNOWN_CURRENCY = "The amount's code is not an ISO 4217 currency";
    /** Start of the answer for an amount in another currency than the ledger's (the ledger code follows). */
    public static final String AMOUNT_OTHER_CURRENCY = "Amounts must be in ";
    /** Answer for a negative amount. */
    public static final String AMOUNT_NEGATIVE = "An amount cannot be negative";
    /** Answer for an amount with more decimals than its currency allows: prefix, the decimals, suffix. */
    public static final String AMOUNT_TOO_MANY_DECIMALS_PREFIX = "Amounts have at most ";
    public static final String AMOUNT_TOO_MANY_DECIMALS_SUFFIX = " decimals";
    public static final int MAX_ID = 64;
    public static final int MAX_APP_CODE = 32;
    public static final int MAX_TEXT = 500;
    public static final int MAX_REFERENCE_TYPE = 64;
    /** How a CASH sale reached the provider (a sale request's optional {@code channel}). */
    public static final String SALE_CHANNEL_PATTERN = "^(CASH|UPI)$";
    public static final String SALE_CHANNEL_MESSAGE = "channel must be CASH or UPI";
    public static final int MAX_REFERENCE_ID = 128;
}
