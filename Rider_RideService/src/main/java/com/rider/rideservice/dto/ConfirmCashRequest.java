package com.rider.rideservice.dto;

import com.rider.rideservice.model.RideConstants;
import jakarta.validation.constraints.Pattern;

/**
 * Optional body of {@code POST /api/v1/ride/rides/{rideId}/confirm-cash}.
 *
 * @param collectedVia {@code CASH} (default when absent) or {@code UPI} (the rider paid the driver's own UPI id);
 *                     any other value is refused with 400
 */
public record ConfirmCashRequest(
        @Pattern(regexp = RideConstants.COLLECTED_VIA_PATTERN, message = RideConstants.COLLECTED_VIA_MESSAGE)
        String collectedVia
) {}
