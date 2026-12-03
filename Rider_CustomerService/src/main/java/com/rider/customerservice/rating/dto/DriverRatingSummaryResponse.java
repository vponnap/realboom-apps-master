package com.rider.customerservice.rating.dto;

/**
 * Contract for GET /drivers/{driverId}/ratings/summary — the assumed future integration
 * point for Rider_DispatchService's acceptance-rate-weighted driver ranking. This service
 * only publishes the endpoint; wiring a caller into Dispatch is explicitly NOT done here
 * (out of scope per the task) and is left for whoever integrates Dispatch against it.
 */
public record DriverRatingSummaryResponse(
        String driverId,
        double averageRating,
        long ratingCount
) {
}
