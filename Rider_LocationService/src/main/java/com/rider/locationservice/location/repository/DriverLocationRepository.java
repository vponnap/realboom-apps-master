package com.rider.locationservice.location.repository;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * Reads and removes each driver's last-known position. Kept as an interface — like
 * {@code GeoIndex} for the spatial index — so the backing store (currently Redis)
 * is swappable without touching {@code DriverLocationService}. Positions are written by
 * {@link DriverPingWriter}, together with the rest of a ping.
 */
public interface DriverLocationRepository {

    /** Returns the driver's last-known position, if it hasn't expired/gone unknown. */
    Optional<StoredLocation> findByDriverId(String driverId);

    /**
     * Last-known positions of several drivers in one round trip. Drivers with no (or an incomplete) stored position
     * are left out of the map.
     */
    Map<String, StoredLocation> findByDriverIds(Collection<String> driverIds);

    /** Removes a driver's last-known position (e.g. going offline). */
    void delete(String driverId);
}
