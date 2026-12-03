package com.rider.rideservice.trip;

import com.rider.rideservice.model.RideStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** DRIVER_NEARBY applies on the way to pickup, inside the radius, by haversine distance. */
class DriverNearbyRulesTest {

    private static final double PICKUP_LAT = 12.9716;
    private static final double PICKUP_LNG = 77.5946;

    @Test
    void onlyWhileTheDriverIsOnTheWay() {
        assertThat(DriverNearbyRules.onTheWay(RideStatus.DRIVER_ASSIGNED)).isTrue();
        assertThat(DriverNearbyRules.onTheWay(RideStatus.DRIVER_ACCEPTED)).isTrue();
        assertThat(DriverNearbyRules.onTheWay(RideStatus.DRIVER_ARRIVING)).isTrue();
        assertThat(DriverNearbyRules.onTheWay(RideStatus.DRIVER_AT_PICKUP)).isFalse();
        assertThat(DriverNearbyRules.onTheWay(RideStatus.RIDE_STARTED)).isFalse();
        assertThat(DriverNearbyRules.onTheWay(null)).isFalse();
    }

    @Test
    void distanceInsideTheRadiusIsReturnedOutsideIsNull() {
        // 0.0045 degrees of latitude is about 500 m, 0.0095 about 1056 m
        Integer near = DriverNearbyRules.distanceWithin(PICKUP_LAT + 0.0045, PICKUP_LNG, PICKUP_LAT, PICKUP_LNG, 1000);
        assertThat(near).isBetween(495, 505);
        assertThat(DriverNearbyRules.distanceWithin(PICKUP_LAT + 0.0095, PICKUP_LNG, PICKUP_LAT, PICKUP_LNG, 1000)).isNull();
        assertThat(DriverNearbyRules.distanceWithin(PICKUP_LAT, PICKUP_LNG, PICKUP_LAT, PICKUP_LNG, 1000)).isZero();
    }

    @Test
    void unknownPointsOrNoRadiusNeverMatch() {
        assertThat(DriverNearbyRules.distanceWithin(null, PICKUP_LNG, PICKUP_LAT, PICKUP_LNG, 1000)).isNull();
        assertThat(DriverNearbyRules.distanceWithin(PICKUP_LAT, PICKUP_LNG, null, null, 1000)).isNull();
        assertThat(DriverNearbyRules.distanceWithin(PICKUP_LAT, PICKUP_LNG, PICKUP_LAT, PICKUP_LNG, 0)).isNull();
    }
}
