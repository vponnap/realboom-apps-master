package com.rider.rideservice.serviceability;

import java.util.Locale;

/**
 * What a city does with a ride whose drop point lies outside it ({@code ride.dropOutsideArea}): allow it, allow it with
 * the outside-area fee Pricing adds, or refuse it.
 */
public enum DropOutsideAreaPolicy {
    ALLOW,
    ALLOW_WITH_FEE,
    BLOCK;

    /** The policy named by a setting value; {@link #ALLOW} (the catalogue default) when blank or not recognised. */
    public static DropOutsideAreaPolicy parse(String value) {
        if (value == null || value.isBlank()) {
            return ALLOW;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return ALLOW;
        }
    }
}
