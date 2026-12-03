package com.rider.rideservice.dto;


import com.rider.rideservice.shared.Money;
import com.rider.rideservice.service.RideFareSplit;
import java.math.BigDecimal;

/**
 * How a finished ride's fare divided, as fixed once on the ride ({@code GET /api/v1/internal/rides/{rideId}/split}).
 * {@code planId}/{@code planVersion} name the commission plan that decided it (null only for a free ride, or a split fixed by
 * the retired fixed fee before every split came from a plan).
 */
public record RideSplitResponse(String rideId, Money fare, Money platformFee, Money driverShare,
                                String planId, Integer planVersion) {

    /** The split with its amounts in {@code currency}. */
    public static RideSplitResponse of(String rideId, RideFareSplit split, String currency) {
        return new RideSplitResponse(rideId, Money.ofNullable(split.fare(), currency), Money.ofNullable(split.platformFee(), currency),
                Money.ofNullable(split.driverShare(), currency), split.planId(), split.planVersion());
    }
}
