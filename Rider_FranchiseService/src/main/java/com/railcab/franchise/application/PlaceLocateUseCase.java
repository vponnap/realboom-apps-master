package com.railcab.franchise.application;

import java.util.Optional;

import com.railcab.franchise.domain.location.LocatedPlace;

/**
 * The deepest place containing a map point (docs/FRANCHISE_PLAN.md step 3, decision D3). Places have no boundaries, so this is the
 * centre-and-radius approximation described on {@link com.railcab.franchise.domain.location.PointPlaceResolver}.
 */
public interface PlaceLocateUseCase {

    /**
     * @param tenantId the organization whose operating cities say which city contains the point; may be null (no city anchor)
     * @param anchorId the place the caller already knows the point is in (the pickup city's place), or null to ask the
     *                 organization's operating cities
     * @return the deepest usable place found under the city that contains the point (the city's own place when nothing deeper
     *         matches), or, with no city, the deepest place whose centre is near enough; empty when no place matches
     * @throws com.railcab.franchise.domain.FranchiseException (INVALID) for coordinates that are not a point on Earth
     */
    Optional<LocatedPlace> locate(String tenantId, double lat, double lng, String anchorId);
}
