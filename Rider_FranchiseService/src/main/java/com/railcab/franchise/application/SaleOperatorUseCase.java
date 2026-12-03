package com.railcab.franchise.application;

import java.util.Optional;

import com.railcab.franchise.domain.PlaceCoverage.CoveringFranchise;

/**
 * Which franchise operates a sale in a place (docs/OPERATING_MODEL_DESIGN.md, section 4). Asked by the booking services of a
 * FRANCHISE organization when a sale is booked; empty means no franchise covers the place, and the booking is refused there.
 */
public interface SaleOperatorUseCase {

    /**
     * The ACTIVE, onboarded franchise of the organization covering the place for the application: the one holding the place or the
     * nearest place above it. Empty when none does, or when the place is unknown or switched off (it or a place above it).
     */
    default Optional<CoveringFranchise> operatorOf(String tenantId, String applicationCode, String locationId) {
        return operatorOf(tenantId, applicationCode, locationId, null, null);
    }

    /**
     * The same, starting from the most specific place: with a point ({@code lat} and {@code lng}), the deepest place containing it
     * under {@code locationId} (the city) is tried first, so a franchise holding a ward inside the city is found; then
     * {@code locationId} itself. At least one of the place and the point is required.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (INVALID) when the organization or application is missing, neither a
     *                                                         place nor a whole point is given, or the point is not on Earth
     */
    Optional<CoveringFranchise> operatorOf(String tenantId, String applicationCode, String locationId, Double lat, Double lng);
}
