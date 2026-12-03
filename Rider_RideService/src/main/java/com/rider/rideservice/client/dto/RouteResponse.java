package com.rider.rideservice.client.dto;

/** Field names match Rider_LocationService's RouteResponse exactly (after envelope unwrap). */
public record RouteResponse(Double distanceKm, Double durationMinutes) {}
