package com.rider.rideservice.dto;

import com.rider.rideservice.model.RideConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Body of {@code POST /api/v1/ride/rides/{rideId}/confirm-collection}.
 *
 * @param channel how the driver collected the fare: {@code CASH} or {@code UPI} (the rider paid the driver's own UPI id); any
 *                other value, or none, is refused with 400
 */
public record ConfirmCollectionRequest(
        @NotBlank(message = RideConstants.CHANNEL_MESSAGE)
        @Pattern(regexp = RideConstants.COLLECTED_VIA_PATTERN, message = RideConstants.CHANNEL_MESSAGE)
        String channel
) {}
