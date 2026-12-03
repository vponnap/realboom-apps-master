package com.rider.rideservice.dto;

import jakarta.validation.constraints.NotBlank;

public record SosAlertRequest(
        @NotBlank String rideId,
        @NotBlank String userId,
        @NotBlank String userType,
        Double lat,
        Double lng,
        String message
) {}
