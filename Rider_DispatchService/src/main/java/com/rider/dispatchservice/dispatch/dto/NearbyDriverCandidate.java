package com.rider.dispatchservice.dispatch.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A geographically-nearby, cache-confirmed-AVAILABLE driver being ranked for a dispatch offer. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NearbyDriverCandidate {
    private String driverId;
    private String driverName;
    private double latitude;
    private double longitude;
    private double distanceKm;
}
