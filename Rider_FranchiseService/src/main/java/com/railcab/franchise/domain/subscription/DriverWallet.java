package com.railcab.franchise.domain.subscription;

import java.math.BigDecimal;

/**
 * Port to Rider_WalletService for what subscriptions need besides the sale: the driver's earnings and dues, and the platform-funded
 * cashback. Wallet being unreachable surfaces as {@code DownstreamUnavailableException}, never as a zero balance.
 */
public interface DriverWallet {

    /** What a driver has earned (payable) and owes, in the deployment currency. */
    record Balance(BigDecimal earnings, BigDecimal dues) {
    }

    Balance balance(String tenantId, String driverUserId);

    /**
     * Credits the cashback to the driver's earnings, paid by the platform (Wallet PROMOTION_CREDIT, reference
     * DRIVER_SUBSCRIPTION_CASHBACK). Idempotent on {@code eventId}: repeating it credits nothing twice.
     */
    void creditCashback(String tenantId, String appCode, String driverUserId, BigDecimal amount, String currency, String eventId);
}
