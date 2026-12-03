package com.rider.rideservice.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.rider.rideservice.time.LegacyZoneLocalDateTimeDeserializer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * {@code scheduledAt}: zone-less ISO text is read as the legacy business zone (Asia/Kolkata by default,
 * what the apps send today); a trailing {@code Z} or an offset such as {@code +05:30} is converted to
 * that zone. The service rejects a value that is not in the future (legacy zone) with HTTP 400.
 */
public record ScheduleRideRequest(
        @NotBlank String customerId,
        @NotNull Double pickupLat,
        @NotNull Double pickupLng,
        String pickupAddress,
        @NotNull Double dropLat,
        @NotNull Double dropLng,
        String dropAddress,
        String vehicleType,
        @NotNull @JsonDeserialize(using = LegacyZoneLocalDateTimeDeserializer.class) LocalDateTime scheduledAt,
        String paymentMethod,
        String notes
) {}
