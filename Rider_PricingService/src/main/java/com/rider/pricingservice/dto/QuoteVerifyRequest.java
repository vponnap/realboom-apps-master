package com.rider.pricingservice.dto;

import jakarta.validation.constraints.NotBlank;

public record QuoteVerifyRequest(
        @NotBlank String quoteToken,
        @NotBlank String vehicleType,
        Double pickupLat,
        Double pickupLng,
        String cityCode
) {
    /** Request without a city (the city is then not compared). */
    public QuoteVerifyRequest(String quoteToken, String vehicleType, Double pickupLat, Double pickupLng) {
        this(quoteToken, vehicleType, pickupLat, pickupLng, null);
    }
}
