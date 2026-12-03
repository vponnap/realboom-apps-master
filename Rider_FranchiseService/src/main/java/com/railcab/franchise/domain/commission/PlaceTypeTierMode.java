package com.railcab.franchise.domain.commission;

/**
 * Whether commission plans set per place type take part in finding the plan for a payment.
 */
public enum PlaceTypeTierMode {
    /** The place-type tier is not looked at; plans are found exactly as before the tier existed. */
    OFF,
    /** The tier is looked up and compared with the plan that is applied, and the difference is logged; the applied plan never changes. */
    SHADOW,
    /** The tier takes part in finding the plan: after the franchise's and the city's own plan, before the vertical-wide one. */
    ON;

    /** True when the tier must be looked up at all. */
    public boolean looksUpTier() {
        return this != OFF;
    }

    /** True when a plan found in the tier is the one applied. */
    public boolean appliesTier() {
        return this == ON;
    }
}
