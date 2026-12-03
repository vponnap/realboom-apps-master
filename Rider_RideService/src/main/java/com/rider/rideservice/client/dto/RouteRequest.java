package com.rider.rideservice.client.dto;

/** POST {LOCATION_SERVICE_URL}/api/v1/internal/location/route request body. */
public record RouteRequest(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng) {}
