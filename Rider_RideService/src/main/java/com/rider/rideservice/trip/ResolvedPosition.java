package com.rider.rideservice.trip;

/**
 * The position a trip check works with.
 *
 * @param lat        latitude, null when {@link #source()} is NONE
 * @param lng        longitude, null when {@link #source()} is NONE
 * @param source     where it came from
 * @param ageSeconds how old it was when used, null when NONE
 */
public record ResolvedPosition(Double lat, Double lng, PositionSource source, Long ageSeconds) {

    /** No usable position. */
    public static ResolvedPosition none() {
        return new ResolvedPosition(null, null, PositionSource.NONE, null);
    }

    public boolean known() {
        return source != PositionSource.NONE && lat != null && lng != null;
    }
}
