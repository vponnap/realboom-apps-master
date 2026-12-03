package com.railcab.wallet.domain;

/** Event / template codes of the notices sent to partner float holders; the organization creates an NMS template for each. */
public final class FloatNotificationCodes {

    private FloatNotificationCodes() {
    }

    /** Sent once when a posting takes the balance below the alert threshold. */
    public static final String LOW_BALANCE = "WALLET_FLOAT_LOW_BALANCE";
    /** Sent when a debit was refused because it would pass the credit limit. */
    public static final String LIMIT_EXCEEDED = "WALLET_FLOAT_LIMIT_EXCEEDED";
}
