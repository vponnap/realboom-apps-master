package com.railcab.franchise.domain.commission;

/**
 * The wallet refused a sale for good: the payer cannot pay it, or their wallet is frozen. A repeat will not change that, so the
 * caller treats the sale as failed (a ride's payment fails) instead of retrying.
 */
public class SaleRefusedException extends RuntimeException {

    private final String walletErrorCode;

    public SaleRefusedException(String walletErrorCode, String message) {
        super(message);
        this.walletErrorCode = walletErrorCode;
    }

    /** The wallet's error code, for example INSUFFICIENT_BALANCE or ACCOUNT_FROZEN. */
    public String walletErrorCode() {
        return walletErrorCode;
    }
}
