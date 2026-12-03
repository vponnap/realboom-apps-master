package com.rider.rideservice.service;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.shared.Money;

import java.math.BigDecimal;

/**
 * Applies a driver assignment's long-pickup fee to a ride's estimated fare, so the fee is in the fare exactly once:
 * the previous assignment's fee (if any) is taken out before the new one is added. A fee of null or 0 removes it.
 * When the ride has no estimated fare (Pricing was down at booking) there is nothing to add to, so no fee is kept.
 */
final class LongPickupFees {

    private LongPickupFees() {
    }

    /** Replaces the ride's long-pickup fee with {@code fee}, adjusting {@code estimatedFare} accordingly. */
    static void apply(RideRequestEntity ride, BigDecimal fee) {
        BigDecimal previous = ride.getLongPickupFee();
        BigDecimal fare = ride.getEstimatedFare();
        if (fare == null) {
            ride.setLongPickupFee(null);
            return;
        }
        BigDecimal base = previous != null ? fare.subtract(previous) : fare;
        BigDecimal charged = fee != null && fee.signum() > 0 ? Money.scale(fee) : null;
        ride.setEstimatedFare(Money.scale(charged != null ? base.add(charged) : base));
        ride.setLongPickupFee(charged);
    }
}
