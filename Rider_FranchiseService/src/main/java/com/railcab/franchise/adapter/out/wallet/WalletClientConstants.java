package com.railcab.franchise.adapter.out.wallet;

/** Wire values of the calls to Rider_WalletService's internal API (service token only). */
final class WalletClientConstants {

    static final String FRANCHISE_COMMISSIONS_PATH = "/api/v1/wallet/internal/franchise-commissions";
    static final String FRANCHISE_AGENT_ALLOCATIONS_PATH = "/api/v1/wallet/internal/franchise-agent-allocations";
    /** One sale with every party's share (a SALE journal), keyed {@link #SALE_KEY_PREFIX} + event id. */
    static final String SALES_PATH = "/api/v1/wallet/internal/sales";
    static final String SALE_KEY_PREFIX = "sale:";
    /** Reads back the SALE journals of some events, for the ledger comparison. */
    static final String SALE_LOOKUPS_PATH = "/api/v1/wallet/internal/sales/lookups";
    /** All or part of a booked sale given back (a SALE_REFUND journal), keyed {@link #SALE_REFUND_KEY_PREFIX} + refund event id. */
    static final String SALE_REFUNDS_PATH = "/api/v1/wallet/internal/sales/refunds";
    static final String SALE_REFUND_KEY_PREFIX = "sale-refund:";
    /** A driver's earnings and dues (GET, path variable: the driver's user id). */
    static final String DRIVER_EARNINGS_PATH = "/api/v1/wallet/internal/drivers/{driverUserId}/earnings";
    /** A platform-funded credit to a driver's earnings (PROMOTION_CREDIT), keyed {@link #PROMOTION_CREDIT_KEY_PREFIX} + event id. */
    static final String DRIVER_PROMOTION_CREDITS_PATH = "/api/v1/wallet/internal/drivers/promotion-credits";
    static final String PROMOTION_CREDIT_KEY_PREFIX = "promotion-credit:";
    /** Field of the wallet's success envelope that carries the answer. */
    static final String RESPONSE_FIELD = "responseObject";
    /** Field of the wallet's error envelope that names what went wrong. */
    static final String ERROR_CODE_FIELD = "errorCode";
    /** The amount inside a money object ({@code {code, value}}). */
    static final String MONEY_VALUE_FIELD = "value";
    /** Wallet answers that a repeat will not change: the sale is refused for good. */
    static final java.util.Set<String> FINAL_SALE_REFUSALS = java.util.Set.of("INSUFFICIENT_BALANCE", "ACCOUNT_FROZEN");
    static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    static final String SERVICE_NAME_HEADER = "X-Rider-Service-Name";
    static final String TENANT_HEADER = "X-Tenant-Id";
    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private WalletClientConstants() {
    }
}
