package com.rider.driverearningsservice.client;

/** Fixed request paths and values of the outbound clients to sibling services. */
public final class ClientConstants {

    private ClientConstants() {
    }

    /** Rider_RideService ride history, relative to the configured ride base URL. */
    public static final String RIDE_HISTORY_PATH = "/rides/history";
    /** Rides fetched in the single history page this service reads. */
    public static final int RIDE_HISTORY_PAGE_SIZE = 500;
    public static final int RIDE_HISTORY_FIRST_PAGE = 0;

    /** Rider_CustomerService driver rating summary, relative to the configured customer base URL. */
    public static final String DRIVER_RATING_SUMMARY_PATH = "/drivers/{driverId}/ratings/summary";

    /** Rider_DispatchService driver acceptance rate, relative to the configured dispatch base URL. */
    public static final String DRIVER_ACCEPTANCE_RATE_PATH = "/drivers/{driverId}/acceptance-rate";

    /** Rider_WalletService internal API, relative to the configured wallet base URL (service token only). */
    public static final String WALLET_EARNINGS_PATH = "/drivers/{driverId}/earnings";
    public static final String WALLET_PAYOUTS_PATH = "/drivers/payouts";
    public static final String WALLET_PAYOUT_RETURNS_PATH = "/drivers/payout-returns";
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    /** Idempotency keys of a payout and of its return in the wallet; the payout id follows. */
    public static final String PAYOUT_KEY_PREFIX = "driver-payout:";
    public static final String PAYOUT_RETURN_KEY_PREFIX = "driver-payout-return:";
    /** Envelope fields of the wallet's answers. */
    public static final String RESPONSE_OBJECT_FIELD = "responseObject";
    public static final String PAYABLE_FIELD = "payable";
    /** The amount inside a money object ({@code {code, value}}). */
    public static final String MONEY_VALUE_FIELD = "value";
    public static final String ERROR_CODE_FIELD = "errorCode";
    /** The wallet's answer when a payout is more than the earnings. */
    public static final String INSUFFICIENT_BALANCE = "INSUFFICIENT_BALANCE";
}
