package com.rider.rideservice.client.dto;

/**
 * POST {PRICING_SERVICE_URL}/api/v1/internal/pricing/long-pickup-fee request body.
 *
 * @param cityCode         the ride's pickup city (null = the organization's default settings)
 * @param vehicleType      the ride's vehicle type
 * @param pickupDistanceKm distance of the assigned driver from the pickup point (km)
 */
public record LongPickupFeeRequest(String cityCode, String vehicleType, Double pickupDistanceKm) {}
