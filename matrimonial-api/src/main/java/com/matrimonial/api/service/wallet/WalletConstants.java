package com.matrimonial.api.service.wallet;

import com.matrimonial.api.util.ApplicationCodeConstants;
import com.matrimonial.api.util.ServiceCallConstants;
import java.util.Set;

/**
 * Fixed values of the Rider_WalletService integration (docs/WALLET_API_CONTRACT.md, internal section). Per-environment
 * values (base URL, token, timeouts, prices) live in {@link com.matrimonial.api.config.WalletProperties}.
 */
public final class WalletConstants {

    private WalletConstants() {
    }

    // Wire: paths (relative to the wallet base URL) and headers.
    public static final String INTERNAL_BASE = "/api/v1/wallet/internal";
    public static final String CONSUME_PATH = INTERNAL_BASE + "/consume";
    public static final String REFUNDS_PATH = INTERNAL_BASE + "/refunds";
    public static final String GRANTS_PATH = INTERNAL_BASE + "/grants";
    public static final String AGENT_LINKS_PATH = INTERNAL_BASE + "/agent-links";
    public static final String AGENT_ACTIVATIONS_PATH = INTERNAL_BASE + "/agent-activations";
    public static final String OFFLINE_COLLECTIONS_PATH = INTERNAL_BASE + "/offline-collections";
    public static final String SERVICE_TOKEN_HEADER = ServiceCallConstants.SERVICE_TOKEN_HEADER;
    public static final String SERVICE_NAME_HEADER = "X-Rider-Service-Name";
    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String IDEMPOTENCY_KEY_HEADER = ServiceCallConstants.IDEMPOTENCY_KEY_HEADER;
    public static final String CORRELATION_ID_MDC_KEY = "correlationId";
    public static final String RESPONSE_OBJECT_FIELD = "responseObject";
    public static final String ERROR_CODE_FIELD = "errorCode";
    public static final String MESSAGE_FIELD = "message";

    /** HTTP statuses worth another attempt (only for calls that carry an idempotency key or are idempotent). */
    public static final Set<Integer> RETRYABLE_STATUSES = Set.of(429, 502, 503, 504);

    // Wallet error codes this service reacts to.
    public static final String INSUFFICIENT_BALANCE = "INSUFFICIENT_BALANCE";

    // Business references and idempotency keys (deterministic, so a retry never double-charges or double-pays).
    public static final String KEY_SEPARATOR = ":";
    /** Idempotency-key namespace (not the application code: changing it would re-key every wallet call). */
    public static final String KEY_PREFIX = "MATRIMONY";
    public static final String REFUND_KEY_SUFFIX = "REFUND";
    public static final String REFERRAL_KEY_PART = "REFERRAL";
    public static final String OFFLINE_COLLECTION_KEY_PART = "OFFLINE_COLLECTION";
    public static final String ONBOARDING_FEE_REFERENCE_TYPE = "MATRIMONY_ONBOARDING_FEE";
    public static final String ACTIVATION_KEY_PART = "ACTIVATION";
    public static final String REFERRAL_REFERENCE_TYPE = "MATRIMONY_REFERRAL";
    public static final String REFERRAL_REWARD_REASON = "Matrimony referral reward";
    public static final String BENEFIT_FAILED_REFUND_REASON = "Matrimony could not grant the purchased benefit";
    public static final String LINK_SOURCE_REFERRAL = "MATRIMONY_REFERRAL";
    public static final String LINK_SOURCE_AGENT_CREATED = "AGENT_CREATED_CUSTOMER";

    // Defaults of WalletProperties.
    public static final String DEFAULT_BASE_URL = "http://localhost:9121";
    public static final String DEFAULT_SERVICE_NAME = ServiceCallConstants.SERVICE_NAME;
    public static final String DEFAULT_APP_CODE = ApplicationCodeConstants.MATRIMONY_APPLICATION_CODE;
    public static final String DEFAULT_ACTION_PRICE = "10.00";
    public static final long DEFAULT_CONNECT_TIMEOUT_MS = 2_000;
    public static final long DEFAULT_READ_TIMEOUT_MS = 5_000;
    public static final int DEFAULT_MAX_ATTEMPTS = 3;
    public static final long DEFAULT_RETRY_INITIAL_BACKOFF_MS = 100;
    public static final long DEFAULT_RETRY_MAX_BACKOFF_MS = 1_000;
}
