package com.rider.rideservice.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.rider.rideservice.time.LegacyZoneLocalDateTimeDeserializer;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * Body of {@code POST /rides/scheduled/{rideId}/reschedule}.
 *
 * @param scheduledAt the new pickup time: zone-less ISO text is the legacy business zone, {@code Z} or an
 *                    offset is converted to it; must be in the future and within the allowed advance window.
 * @param customerId  optional owner id; ignored when the caller's token is a customer token (the token's
 *                    own id is used), required for service callers that act on a customer's behalf.
 */
public record RescheduleRideRequest(
        @NotNull @JsonDeserialize(using = LegacyZoneLocalDateTimeDeserializer.class) LocalDateTime scheduledAt,
        String customerId) {}
