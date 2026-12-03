package com.rider.locationservice.maps.route;

import com.rider.locationservice.maps.MapsConstants;
import com.rider.locationservice.maps.dto.RouteResponse;

import java.util.List;

/**
 * Shared math used by every {@link RouteProvider}: straight-line distance
 * for a degraded estimate when a provider call fails, the duration guard
 * that keeps a real trip from showing "0 min", and consistent rounding of
 * distance/duration for display.
 */
public final class RouteMath {

    private RouteMath() {}

    public static RouteResponse haversineFallback(double pickupLat, double pickupLng, double dropLat, double dropLng) {
        double distKm = haversineKm(pickupLat, pickupLng, dropLat, dropLng);
        double durationMin = distKm / MapsConstants.FALLBACK_SPEED_KM_PER_MINUTE;
        return RouteResponse.builder()
                .distanceKm(round(distKm))
                .durationMinutes(round(durationMin))
                .geometry(List.of())
                .estimated(true)
                .build();
    }

    /**
     * The provider's duration in minutes, or, when it sent none (or zero) for a trip with a distance, an estimate from
     * the distance at city speed. A zero-distance trip stays at zero.
     */
    public static double durationMinutesOrEstimate(double distanceKm, double durationMinutes) {
        if (durationMinutes > 0 || distanceKm <= 0) {
            return durationMinutes;
        }
        return distanceKm / MapsConstants.FALLBACK_SPEED_KM_PER_MINUTE;
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double R = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static Double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
