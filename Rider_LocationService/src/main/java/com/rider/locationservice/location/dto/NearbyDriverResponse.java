package com.rider.locationservice.location.dto;

import lombok.Builder;
import lombok.Data;

/**
 * A driver found within the search radius. This service does not know availability/status
 * (online, on-trip, offline) or vehicle type — see README "API boundary" section. Callers
 * (Dispatch/Driver service) are expected to cross-reference these IDs against their own
 * driver-status data before offering a ride.
 */
@Data
@Builder
public class NearbyDriverResponse {
    private String driverId;
    private double latitude;
    private double longitude;
    private double distanceKm;
}
