package com.rider.rideservice.activeride;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;

/**
 * The few fields of a ride that the location relay needs on every ping: who is on it, its status and owner (to authorise
 * the ping), and the pickup point, city and whether the customer was already told the driver is nearby (to decide the
 * one DRIVER_NEARBY alert without a database read).
 *
 * @param driverNearbyNotified true once DRIVER_NEARBY went out; the claim in the database stays the real guard
 */
public record RideAccessSnapshot(String rideId, RideStatus status, String customerId, String driverId, String tenantId,
                                 Double pickupLat, Double pickupLng, String cityCode, boolean driverNearbyNotified) {

    /** A snapshot without the pickup fields (no nearby check possible). */
    public RideAccessSnapshot(String rideId, RideStatus status, String customerId, String driverId, String tenantId) {
        this(rideId, status, customerId, driverId, tenantId, null, null, null, false);
    }

    public static RideAccessSnapshot of(RideRequestEntity ride) {
        return new RideAccessSnapshot(ride.getId(), ride.getStatus(), ride.getCustomerId(), ride.getDriverId(),
                ride.getTenantId(), ride.getPickupLat(), ride.getPickupLng(), ride.getCityCode(),
                ride.getDriverNearbyNotifiedAt() != null);
    }
}
