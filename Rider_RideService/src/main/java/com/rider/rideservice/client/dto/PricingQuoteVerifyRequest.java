package com.rider.rideservice.client.dto;

/**
 * POST {PRICING_SERVICE_URL}/api/v1/pricing/quote/verify request body — field names match
 * Rider_PricingService's QuoteVerifyRequest exactly (vehicleType is @NotBlank there).
 */
public record PricingQuoteVerifyRequest(String quoteToken, String vehicleType, Double pickupLat, Double pickupLng) {}
