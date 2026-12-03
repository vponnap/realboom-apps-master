package com.rider.rideservice.dto;

import com.rider.rideservice.service.SosConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Operator request to move an SOS alert on.
 *
 * @param status ACKNOWLEDGED or RESOLVED
 * @param note   optional note kept with the change
 */
public record SosStatusUpdateRequest(
        @NotBlank String status,
        @Size(max = SosConstants.NOTE_MAX_LENGTH) String note) {
}
