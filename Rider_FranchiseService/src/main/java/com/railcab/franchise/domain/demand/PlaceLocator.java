package com.railcab.franchise.domain.demand;

import java.util.Optional;

/** Which franchise place a map point is in: the place linked to the operating city that contains the point (Rider_ConfigService). */
public interface PlaceLocator {

    /**
     * The place id of the city containing the point, for the organization. Empty when the point is in no city, the city is
     * linked to no place, or the city list cannot be read right now (never an error).
     */
    Optional<String> placeAt(double lat, double lng, String tenantId);
}
