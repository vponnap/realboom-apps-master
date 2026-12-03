package com.rider.pricingservice.domain;

import java.util.Locale;

/** Values of the {@code ride.dropOutsideArea} setting: what happens when the drop lies outside the pickup city. */
public enum DropOutsideAreaPolicy {
    /** Allowed at no extra charge (the default). */
    ALLOW,
    /** Allowed with {@code pricing.outsideArea.perKmFee} for every km of the drop's distance outside the city. */
    ALLOW_WITH_FEE,
    /** Refused by Rider_RideService; Pricing still prices it without a fee. */
    BLOCK;

    /** The policy named by {@code value} (case-insensitive), or {@code fallback} when blank or unknown. */
    public static DropOutsideAreaPolicy parse(String value, DropOutsideAreaPolicy fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
