package com.railcab.franchise.domain.location;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Port to the approximate centres of the shared places (V22). Like the places themselves, centres are platform-wide reference data
 * with no organization.
 */
public interface PlaceGeometryStore {

    /** A place that has a centre, as the locate query sees it. */
    record PlaceCandidate(String id, LocationType type, PlaceCentroid centroid) {
    }

    /**
     * The places whose centre is close enough to the point that it may lie within their radius (a cheap box test; the exact distance
     * is checked by {@link PointPlaceResolver}). Inactive places are included: the resolver drops a place that is not usable.
     */
    List<PlaceCandidate> near(double lat, double lng);

    /** The centres of these places; a place without one is absent from the answer. */
    Map<String, PlaceCentroid> centroids(Collection<String> ids);

    /** Stores the centre (and radius) of a place, replacing the one it had. */
    void saveCentroid(String id, PlaceCentroid centroid);
}
