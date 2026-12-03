package com.rider.rideservice.model;

import java.util.Locale;

/**
 * Output form of a ride's payment method. Rides store what the app sent at booking (historically mixed case, e.g.
 * {@code "Cash"}), and every comparison in this service is case-insensitive, so the stored value is left as it is; only
 * responses use the upper-case form of the API contract ({@code CASH}, {@code UPI}, {@code CARD}, {@code WALLET} ...).
 */
public final class PaymentMethods {

    /** Shown when a ride has no payment method recorded (the booking default is cash). */
    public static final String DEFAULT_DISPLAY = "CASH";

    private PaymentMethods() {
    }

    /** The upper-case method for a response: trimmed and upper-cased, {@link #DEFAULT_DISPLAY} when blank. */
    public static String display(String stored) {
        if (stored == null || stored.isBlank()) {
            return DEFAULT_DISPLAY;
        }
        return stored.trim().toUpperCase(Locale.ROOT);
    }
}
