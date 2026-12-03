package com.rider.locationservice.maps.route;

import com.rider.locationservice.maps.dto.RouteResponse;

/**
 * A routing backend that can turn a pickup/drop pair into a distance, ETA,
 * and route geometry. Implementations are registered as named Spring beans
 * (bean name = provider key, e.g. "osrm", "google") and selected at startup
 * by {@link RouteProviderConfig} based on {@code rider.maps.route-provider}.
 * Per HLD ADR-004, this abstraction exists even though only one provider
 * (OSRM) is initially deployed — adding a new backend means adding a new
 * implementation, nothing here or in the selection logic needs to change.
 */
public interface RouteProvider {

    /** Distance, duration and the full route geometry. */
    default RouteResponse route(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng) {
        return route(pickupLat, pickupLng, dropLat, dropLng, true);
    }

    /**
     * @param includeGeometry false when only distance and duration are needed: the provider is asked for no geometry
     *                        (smaller, faster response) and the result's geometry is empty
     */
    RouteResponse route(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng, boolean includeGeometry);
}
