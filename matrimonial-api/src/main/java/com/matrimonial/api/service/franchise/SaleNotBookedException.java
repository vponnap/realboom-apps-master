package com.matrimonial.api.service.franchise;

/**
 * The franchise service answered a posting that carried a payment without booking it as a Wallet SALE journal (its answer was not
 * {@code SALE_BOOKED}, for example {@code SALES_JOURNAL_DISABLED} while its sales journal is switched off). Nobody was charged or
 * credited, so the caller must keep the sale pending and try again later; it must never mark it posted.
 */
public class SaleNotBookedException extends RuntimeException {

    private final String walletStatus;

    public SaleNotBookedException(String eventId, String walletStatus) {
        super("Sale " + eventId + " was not booked by the sales journal (wallet status " + walletStatus + ")");
        this.walletStatus = walletStatus;
    }

    /** The {@code wallet} value the franchise service answered (may be null). */
    public String walletStatus() {
        return walletStatus;
    }
}
