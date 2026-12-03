package com.rider.dispatchservice.dispatch.service;

import com.railcab.configclient.city.GeoMath;
import com.railcab.configclient.city.GeoPoint;

import java.util.List;

/**
 * A queue-enabled zone (airport, railway station ...) from Rider_PricingService, reduced to what the airport queue
 * needs: its boundary.
 *
 * @param polygon the boundary, at least three points
 */
public record QueueZone(String id, String name, List<GeoPoint> polygon) {

    public QueueZone {
        polygon = List.copyOf(polygon);
    }

    /** Whether the point is inside the zone (on the edge counts as inside). */
    public boolean contains(double lat, double lng) {
        return GeoMath.pointInPolygon(new GeoPoint(lat, lng), polygon);
    }
}
