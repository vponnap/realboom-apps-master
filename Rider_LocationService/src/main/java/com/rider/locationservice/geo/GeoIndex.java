package com.rider.locationservice.geo;

import java.util.List;

/**
 * Tracks online drivers' live positions and answers "who's near this point"
 * queries. Kept as an interface — like {@code RouteProvider} for maps — so
 * the indexing backend (currently Redis + H3) is swappable without touching
 * callers.
 */
public interface GeoIndex {

    /** Removes a driver from the index entirely (e.g. going offline). */
    void removeDriver(String driverId);

    /** Returns driver IDs within roughly {@code radiusKm} of the given point. Order is not guaranteed. */
    List<String> findNearbyDriverIds(double lat, double lng, double radiusKm);
}
