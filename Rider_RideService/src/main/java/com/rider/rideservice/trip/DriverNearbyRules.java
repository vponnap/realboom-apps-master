package com.rider.rideservice.trip;

import com.rider.rideservice.model.RideStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * When the "driver is near you" alert (DRIVER_NEARBY, docs/RIDE_FLOW_FIXES_2026-11.md F1) applies, as pure functions: the
 * driver is still on the way (DRIVER_ASSIGNED, DRIVER_ACCEPTED or DRIVER_ARRIVING) and the ping's great-circle
 * (haversine) distance to the pickup point is within the city's radius. No state, no I/O.
 */
public final class DriverNearbyRules {

    /** Statuses in which the driver is on the way to the pickup point. */
    public static final Set<RideStatus> ON_THE_WAY = EnumSet.of(
            RideStatus.DRIVER_ASSIGNED, RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ARRIVING);

    private DriverNearbyRules() {
    }

    /** True while the driver is on the way to the pickup point. */
    public static boolean onTheWay(RideStatus status) {
        return status != null && ON_THE_WAY.contains(status);
    }

    /**
     * The driver's whole-meter haversine distance to the pickup when it is within {@code radiusMeters}, else null (also
     * null when either point is unknown or the radius is not positive).
     */
    public static Integer distanceWithin(Double driverLat, Double driverLng, Double pickupLat, Double pickupLng,
                                         int radiusMeters) {
        if (radiusMeters <= 0) {
            return null;
        }
        Integer distance = TripLocationRules.distanceMeters(driverLat, driverLng, pickupLat, pickupLng);
        return distance != null && distance <= radiusMeters ? distance : null;
    }
}
