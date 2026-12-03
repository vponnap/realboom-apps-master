package com.rider.customerservice.customer.service;

/** Fixed values of the welcome-credits grant. */
public final class WelcomeCreditsConstants {

    public static final String REASON = "Welcome credits for a new customer";
    public static final String REFERENCE_TYPE = "WELCOME_CREDITS";
    public static final String IDEMPOTENCY_KEY_PREFIX = "welcome-credits:";

    /** The key was already used with another amount, so this customer has their credits. */
    public static final String ALREADY_GRANTED_ERROR = "IDEMPOTENCY_CONFLICT";

    private WelcomeCreditsConstants() {
    }
}
