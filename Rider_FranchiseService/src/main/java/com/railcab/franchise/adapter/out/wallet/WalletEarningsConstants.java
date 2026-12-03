package com.railcab.franchise.adapter.out.wallet;

/** Paths, headers and fields of the wallet's earnings reads and payout calls (Rider_WalletService, docs/WALLET_API_CONTRACT.md). */
final class WalletEarningsConstants {

    /** Internal earnings reads (service token): {@code /{AGENT|FRANCHISE}/{ownerId}/balance|entries|payouts}. */
    static final String EARNINGS_PATH = "/api/v1/wallet/internal/earnings/{ownerType}/{ownerId}";
    static final String BALANCE_SUFFIX = "/balance";
    static final String ENTRIES_SUFFIX = "/entries";
    static final String PAYOUTS_SUFFIX = "/payouts";
    /** The person's own payout calls (their bearer token): an agent's earnings, and a franchise's. */
    static final String AGENT_PAYOUTS_PATH = "/api/v1/wallet/me/payouts";
    static final String FRANCHISE_PAYOUTS_PATH = "/api/v1/wallet/me/franchises/{franchiseId}/payouts";

    static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    static final String SERVICE_NAME_HEADER = "X-Rider-Service-Name";
    static final String TENANT_HEADER = "X-Tenant-Id";
    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    static final String RESPONSE_OBJECT = "responseObject";
    static final String ERROR_CODE = "errorCode";
    static final String MESSAGE = "message";
    static final String CONTENT = "content";
    static final String MONEY_CODE = "code";
    static final String MONEY_VALUE = "value";

    static final String DEFAULT_REFUSAL = "The wallet refused the request";

    private WalletEarningsConstants() {
    }
}
