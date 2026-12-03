package com.rider.driverearningsservice.payout;

/** Fixed values of the driver payout feature. */
public final class PayoutConstants {

    private PayoutConstants() {
    }

    /** Status of a payout request that has not been processed yet (stored value; do not change). */
    public static final String STATUS_PENDING = "PENDING";
    /** Sent to the bank (stored value). */
    public static final String STATUS_COMPLETED = "COMPLETED";
    /** Not paid: refused by staff; with Wallet payouts the amount goes back to the driver's Wallet earnings (stored value). */
    public static final String STATUS_REJECTED = "REJECTED";

    /** The staff payout list: a page holds at most this many, newest first. */
    public static final int ADMIN_PAGE_MAX = 100;
    public static final int ADMIN_PAGE_DEFAULT = 20;
    public static final int MAX_ADMIN_NOTE = 500;
    public static final int MAX_UTR = 64;

    /** Smallest amount a driver may request, as the Bean Validation decimal string. */
    public static final String MIN_PAYOUT_AMOUNT = "100.0";
    public static final String MIN_PAYOUT_AMOUNT_MESSAGE = "requestedAmount must be at least " + MIN_PAYOUT_AMOUNT;

    /** Account number masking: only the last few digits are shown, after the mask. */
    public static final int ACCOUNT_VISIBLE_DIGITS = 4;
    public static final String ACCOUNT_MASK = "****";
}
