package com.rider.dispatchservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * One geo zone as Rider_PricingService's internal {@code GET /api/v1/internal/pricing/geo-zones} returns it. Only the
 * fields dispatch needs are mapped; Pricing owns the zone and may add more.
 *
 * @param polygonCoordinates the boundary as {@code [[lat, lng], ...]}
 * @param queueEnabled       whether pickups inside the zone are served from a driver queue (airport, station)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PricingGeoZone(
        String id,
        String name,
        String zoneType,
        String city,
        List<List<Double>> polygonCoordinates,
        Boolean queueEnabled,
        Boolean active
) {
}
