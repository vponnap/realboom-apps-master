package com.rider.rideservice.service;

import java.math.BigDecimal;

/**
 * How a fare divides between the platform and the driver, as the central commission plan decided it (see
 * {@link RideFeeSource}); the two parts always add up to the fare. {@code planId}/{@code planVersion} name that plan, and are
 * null only for a free ride (nothing to divide). This app never computes a fee percentage of its own.
 */
public record RideFareSplit(BigDecimal fare, BigDecimal platformFee, BigDecimal driverShare, String planId, Integer planVersion) {

    /** A split decided by no plan: only a free ride, where nobody takes a fee. */
    public RideFareSplit(BigDecimal fare, BigDecimal platformFee, BigDecimal driverShare) {
        this(fare, platformFee, driverShare, null, null);
    }
}
