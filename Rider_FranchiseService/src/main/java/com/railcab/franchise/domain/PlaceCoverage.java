package com.railcab.franchise.domain;

import java.util.Optional;

/**
 * Which franchise covers a place for an application: the ACTIVE and ONBOARDED franchise of the organization that holds the place itself or
 * the nearest place above it. Places of one organization and application never overlap (a place, its ancestors and its
 * descendants are exclusive), so there is at most one answer.
 */
public interface PlaceCoverage {

    /** A franchise covering a place, and the place it actually holds (the place asked for or one above it). */
    record CoveringFranchise(String franchiseId, String code, String heldLocationId) {
    }

    Optional<CoveringFranchise> coveringFranchise(String tenantId, String applicationCode, String locationId);
}
