package com.rider.admin.ridedispute.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.admin.ridedispute.domain.DisputeResolution;
import com.rider.admin.ridedispute.domain.RideDisputeConstants;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.rider.admin.shared.money.Money;

/**
 * Body of {@code PATCH /api/v1/admin/rides/disputes/{rideId}}. {@code finalFare} ({code, value}, or a legacy number read
 * in the deployment currency) is required (and at least 0) for
 * ADJUST and ignored otherwise; {@code note} is required, at most 500 characters.
 */
public record ResolveRideDisputeRequest(
        @NotNull(message = RideDisputeConstants.RESOLUTION_REQUIRED) DisputeResolution resolution,
        Money finalFare,
        @NotBlank(message = RideDisputeConstants.NOTE_REQUIRED)
        @Size(max = RideDisputeConstants.NOTE_MAX_LENGTH, message = RideDisputeConstants.NOTE_TOO_LONG) String note) {

    /** A final fare is never negative. */
    @JsonIgnore
    @AssertTrue(message = RideDisputeConstants.FINAL_FARE_NEGATIVE)
    public boolean isFinalFareNotNegative() {
        return finalFare == null || finalFare.value().signum() >= 0;
    }

    /** ADJUST needs a final fare; the other resolutions do not. */
    @JsonIgnore
    @AssertTrue(message = RideDisputeConstants.FINAL_FARE_REQUIRED)
    public boolean isFinalFareGivenWhenAdjusting() {
        return resolution == null || !resolution.requiresFinalFare() || finalFare != null;
    }
}
