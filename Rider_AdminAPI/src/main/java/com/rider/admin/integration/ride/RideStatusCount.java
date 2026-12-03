package com.rider.admin.integration.ride;

/**
 * One group of RideService's ride-status aggregate ({@code GET /api/v1/internal/admin/rides/status-counts}).
 *
 * @param status      RideService ride status name
 * @param cancelledBy who cancelled, as stored on the ride, or null
 * @param count       rides in the group
 */
public record RideStatusCount(String status, String cancelledBy, long count) {
}
