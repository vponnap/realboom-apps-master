package com.rider.driverearningsservice.client.dto;

/** Mirrors Rider_CustomerService's DriverRatingSummaryResponse. */
public record DriverRatingSummary(String driverId, double averageRating, long ratingCount) {
}
