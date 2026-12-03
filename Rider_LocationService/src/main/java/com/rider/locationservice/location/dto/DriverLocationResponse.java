package com.rider.locationservice.location.dto;

import lombok.Builder;
import lombok.Data;

/** Last-known (filtered) location of a driver, as held ephemerally in Redis — non-authoritative. */
@Data
@Builder
public class DriverLocationResponse {
    private String driverId;
    private double latitude;
    private double longitude;
    private long timestampMs;
}
