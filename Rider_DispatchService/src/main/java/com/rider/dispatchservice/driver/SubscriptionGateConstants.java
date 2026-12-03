package com.rider.dispatchservice.driver;

/**
 * Error codes and messages of the go-online subscription check (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D11). The codes are
 * read by the Driver app, which shows its own translated text; the messages are the English fallback.
 */
public final class SubscriptionGateConstants {

    /** The organization requires a subscription and the driver has none that covers now. */
    public static final String SUBSCRIPTION_REQUIRED = "SUBSCRIPTION_REQUIRED";
    public static final String SUBSCRIPTION_REQUIRED_MESSAGE = "Subscribe to a driver plan to go online.";

    /** The last renewal was not taken because the driver's dues are over the organization's limit. */
    public static final String SUBSCRIPTION_BLOCKED_DUES = "SUBSCRIPTION_BLOCKED_DUES";
    public static final String SUBSCRIPTION_BLOCKED_DUES_MESSAGE =
            "Your dues are over the limit, so your subscription could not be renewed. Pay your dues to go online.";

    /** Franchise could not be reached and the driver's last known answer did not let them work. */
    public static final String SUBSCRIPTION_CHECK_UNAVAILABLE = "SUBSCRIPTION_CHECK_UNAVAILABLE";
    public static final String SUBSCRIPTION_CHECK_UNAVAILABLE_MESSAGE =
            "We could not check your subscription right now. Please try again in a minute.";

    /** Franchise's reason when the dues limit blocked the renewal. */
    public static final String REASON_DUES_LIMIT = "DUES_LIMIT";

    private SubscriptionGateConstants() {
    }
}
