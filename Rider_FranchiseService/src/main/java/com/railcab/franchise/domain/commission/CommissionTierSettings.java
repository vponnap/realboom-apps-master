package com.railcab.franchise.domain.commission;

/**
 * Settings of the place-type tier of commission plan resolution.
 *
 * @param mode OFF, SHADOW or ON; null means OFF
 */
public record CommissionTierSettings(PlaceTypeTierMode mode) {

    public CommissionTierSettings {
        mode = mode == null ? PlaceTypeTierMode.OFF : mode;
    }

    /** The tier is not used: the behaviour of a service that has no such tier. */
    public static CommissionTierSettings off() {
        return new CommissionTierSettings(PlaceTypeTierMode.OFF);
    }
}
