package com.rider.rideservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CreateRideRequest(
        @NotBlank String customerId,
        @NotNull Double pickupLat,
        @NotNull Double pickupLng,
        String pickupAddress,
        @NotNull Double dropLat,
        @NotNull Double dropLng,
        String dropAddress,
        String vehicleType,
        String promoCode,
        String paymentMethod,
        String notes,
        List<String> ridePreferences
) {}
