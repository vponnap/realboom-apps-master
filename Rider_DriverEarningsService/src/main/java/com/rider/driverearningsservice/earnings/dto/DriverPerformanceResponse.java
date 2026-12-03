package com.rider.driverearningsservice.earnings.dto;

/**
 * Ported subset of Rider_BookingsAPI's DriverPerformanceResponse. missedRides/declinedRides/
 * recentFeedback/recentRequestEvents are dropped — Rider_DispatchService owns the
 * accept/decline/expiry event log now and exposes no per-driver raw-count/list endpoint for
 * them (only its own acceptanceRate EMA, which acceptanceRate below already surfaces). The
 * Flutter model already defaults these to 0/empty when absent from the JSON body, so this is
 * a silent accepted-narrower shape, not a breaking change.
 */
public record DriverPerformanceResponse(
        double averageRating,
        long feedbackCount,
        long completedTrips,
        long cancelledTrips,
        double acceptanceRate
) {
}
