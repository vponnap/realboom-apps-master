package com.rider.rideservice.client;

/** The wallet answered a settlement with a 4xx: a real answer, not an outage. */
public class WalletRejectedException extends RuntimeException {

    private final String errorCode;

    public WalletRejectedException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /** @return the wallet's machine-readable code, or null when the answer carried none */
    public String errorCode() {
        return errorCode;
    }
}
