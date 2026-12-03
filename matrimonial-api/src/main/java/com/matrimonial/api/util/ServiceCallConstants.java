package com.matrimonial.api.util;

/**
 * Wire values shared by every service-to-service call this API makes or accepts (wallet, UAM, DMS, search, NMS, payment,
 * workflow). Feature constants that predate this class (for example {@code WalletConstants.SERVICE_TOKEN_HEADER}) point
 * here so there is one copy of each literal.
 */
public final class ServiceCallConstants {

    /** Header carrying the shared Rider service credential. Never given to browser or mobile clients. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";

    /** Header carrying the gateway forward key that Rider_DMS and Rider_SearchAPI expect. */
    public static final String GATEWAY_TOKEN_HEADER = "X-Gateway-Token";

    /** Header carrying the idempotency key of a value-moving call. */
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    /** Header carrying the organization a call acts for. */
    public static final String TENANT_HEADER = "X-Tenant-Id";

    /** Lower bound of every outbound call timeout, whatever is configured. */
    public static final long MIN_CALL_TIMEOUT_MS = 1000;

    /** This application's name as a source/caller towards other Rider services. */
    public static final String SERVICE_NAME = "matrimonial-api";

    private ServiceCallConstants() {
    }
}
