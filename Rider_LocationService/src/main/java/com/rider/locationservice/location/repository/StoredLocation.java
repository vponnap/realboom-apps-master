package com.rider.locationservice.location.repository;

/**
 * A driver's last-known position as held by {@link DriverLocationRepository}.
 *
 * @param tenantId the organization the position was reported in; null for positions stored before organizations
 */
public record StoredLocation(double latitude, double longitude, long timestampMs, String tenantId) {

    /** A position that belongs to no organization. */
    public StoredLocation(double latitude, double longitude, long timestampMs) {
        this(latitude, longitude, timestampMs, null);
    }
}
