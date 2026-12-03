package com.rider.rideservice.service;

/**
 * What {@link RideFareQuoter} prices: the trip's two points, the (normalized) vehicle type, an optional promo code, the
 * customer it is quoted for and the pickup city resolved at booking (null lets Pricing resolve it).
 */
public record RideFareQuery(
        Double pickupLat,
        Double pickupLng,
        Double dropLat,
        Double dropLng,
        String vehicleType,
        String promoCode,
        String customerId,
        String cityCode
) {
}
