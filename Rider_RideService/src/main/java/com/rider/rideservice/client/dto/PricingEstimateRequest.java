package com.rider.rideservice.client.dto;

/**
 * POST {PRICING_SERVICE_URL}/api/v1/pricing/estimate request body — field names match
 * Rider_PricingService's FareEstimateRequest exactly. distanceKm/durationMinutes are
 * required there (@NotNull), so this service must resolve them (via LocationServiceClient's
 * /location/route) before calling Pricing.
 * <p>
 * {@code cityCode} is the pickup city Ride resolved (null lets Pricing resolve it from the pickup point itself).
 */
public record PricingEstimateRequest(
        Double pickupLat,
        Double pickupLng,
        Double dropLat,
        Double dropLng,
        Double distanceKm,
        Double durationMinutes,
        String vehicleType,
        Double waitingMinutes,
        String promoCode,
        String userId,
        String cityCode
) {}
