package com.rider.admin.surge;

/** Fixed values of the admin zone-surge feature (limits match Rider_PricingService's zone surge rules). */
public final class SurgeConstants {

    private SurgeConstants() {
    }

    /** Smallest manual zone surge multiplier (1.0 = no surge). */
    public static final String MIN_MULTIPLIER = "1.0";
    /** Largest manual zone surge multiplier. */
    public static final String MAX_MULTIPLIER = "10.0";
    /** Multiplier recorded in the history when a manual surge is removed. */
    public static final double CLEARED_MULTIPLIER = 1.0;
    /** Message of a successful removal. */
    public static final String OVERRIDE_REMOVED_MESSAGE = "Surge override removed";
}
