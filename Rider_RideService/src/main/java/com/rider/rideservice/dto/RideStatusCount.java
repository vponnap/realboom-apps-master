package com.rider.rideservice.dto;

/**
 * One group of the admin ride-status aggregate: how many rides of the caller's organization have this status and this
 * {@code cancelledBy} value (null when not cancelled or not recorded).
 *
 * @param status      ride status name
 * @param cancelledBy who cancelled, as stored on the ride, or null
 * @param count       rides in the group
 */
public record RideStatusCount(String status, String cancelledBy, long count) {
}
