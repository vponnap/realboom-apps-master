package com.rider.locationservice.location.dto;

import lombok.Builder;
import lombok.Data;

/**
 * Outcome of running a raw ping through {@link com.rider.locationservice.geo.LocationFilterService}
 * and indexing it. The filter never hard-rejects a ping (it fails open) — it either passes the raw
 * point through unchanged (first ping, or filter disabled) or smooths/damps it. {@code accepted} is
 * only false when the ping failed validation before ever reaching the filter (handled as a 400 by
 * the global exception handler, so in practice every response returned from this endpoint has
 * accepted=true).
 */
@Data
@Builder
public class LocationPingResponse {
    private boolean accepted;
    private String reason;
    private double rawLatitude;
    private double rawLongitude;
    private double storedLatitude;
    private double storedLongitude;
    private long timestampMs;
}
