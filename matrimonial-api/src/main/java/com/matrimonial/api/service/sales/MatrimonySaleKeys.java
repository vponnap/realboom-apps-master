package com.matrimonial.api.service.sales;

import com.matrimonial.api.service.wallet.WalletConstants;

import java.time.Duration;

/** Builds a matrimony sale's event id (its idempotency key) and the wait before its next try. Pure functions. */
public final class MatrimonySaleKeys {

    private MatrimonySaleKeys() {
    }

    /** @return {@code MATRIMONY:SALE:<paymentTransactionId>}, the event id of a gateway purchase */
    public static String gatewaySaleEventId(String paymentTransactionId) {
        return String.join(WalletConstants.KEY_SEPARATOR, WalletConstants.KEY_PREFIX,
                MatrimonySalesConstants.GATEWAY_SALE_KEY_PART, paymentTransactionId);
    }

    /** @return {@code MATRIMONY:OFFLINE_SALE:<profileId>}, the event id of a profile's offline onboarding fee */
    public static String offlineSaleEventId(String profileId) {
        return String.join(WalletConstants.KEY_SEPARATOR, WalletConstants.KEY_PREFIX,
                MatrimonySalesConstants.OFFLINE_SALE_KEY_PART, profileId);
    }

    /** @return {@code MATRIMONY:ACTIVATION:<customerUserId>}, the event id of a customer's activation (one per customer) */
    public static String activationEventId(String customerUserId) {
        return String.join(WalletConstants.KEY_SEPARATOR, WalletConstants.KEY_PREFIX,
                MatrimonySalesConstants.ACTIVATION_KEY_PART, customerUserId);
    }

    /** @return {@code MATRIMONY:SALE_REVERSAL:<refundId>}, the event id of the reversal of a refunded sale (one per refund) */
    public static String saleReversalEventId(String refundId) {
        return String.join(WalletConstants.KEY_SEPARATOR, WalletConstants.KEY_PREFIX,
                MatrimonySalesConstants.SALE_REVERSAL_KEY_PART, refundId);
    }

    /**
     * @param failures how many tries failed before this one (0 for the first failure)
     * @return {@code base x 2^failures}, never more than {@code max}
     */
    public static Duration backoff(int failures, Duration base, Duration max) {
        int shift = Math.max(0, Math.min(failures, MatrimonySalesConstants.MAX_BACKOFF_SHIFT));
        Duration delay = base.multipliedBy(1L << shift);
        return delay.compareTo(max) > 0 ? max : delay;
    }

    /** @return what the sale is posted for: what the buyer paid less what refunds took off it before it was ever sent */
    public static java.math.BigDecimal netAmount(com.matrimonial.api.domain.sales.MatrimonySale sale) {
        java.math.BigDecimal refunded = sale.getRefundedAmount() == null ? java.math.BigDecimal.ZERO : sale.getRefundedAmount();
        return sale.getAmount().subtract(refunded).max(java.math.BigDecimal.ZERO);
    }

    /** @return the text cut to what a sale keeps */
    public static String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= MatrimonySalesConstants.MAX_ERROR_LENGTH ? text : text.substring(0, MatrimonySalesConstants.MAX_ERROR_LENGTH);
    }
}
