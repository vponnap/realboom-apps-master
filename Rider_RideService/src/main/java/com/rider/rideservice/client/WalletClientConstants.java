package com.rider.rideservice.client;

/** Wire constants for calls to Rider_WalletService's internal API. */
public final class WalletClientConstants {

    /** Relative to the wallet's internal base URL (which already ends in /api/v1/wallet/internal). */
    public static final String RIDE_SETTLEMENTS_PATH = "/ride-settlements";

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String SERVICE_NAME_HEADER = "X-Rider-Service-Name";
    public static final String SERVICE_NAME = "rider-ride-service";

    public static final String ERROR_CODE_FIELD = "errorCode";

    private WalletClientConstants() {
    }
}
