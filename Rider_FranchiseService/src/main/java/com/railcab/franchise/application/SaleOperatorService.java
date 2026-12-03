package com.railcab.franchise.application;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.PlaceCoverage;
import com.railcab.franchise.domain.PlaceCoverage.CoveringFranchise;
import com.railcab.franchise.domain.location.LocatedPlace;
import com.railcab.franchise.domain.location.LocationStore;

/**
 * Finds the franchise covering a sale: from the most specific place of its point when one is given (a ward inside the pickup city),
 * then from the place the caller named (the city). A place that is unknown or switched off is covered by nobody.
 */
@Service
public class SaleOperatorService implements SaleOperatorUseCase {

    private final PlaceCoverage coverage;
    private final LocationStore locations;
    /** Finds the place of a point; null (tests of the place-only lookup) skips the point. */
    private final PlaceLocateUseCase locator;

    public SaleOperatorService(PlaceCoverage coverage, LocationStore locations) {
        this(coverage, locations, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SaleOperatorService(PlaceCoverage coverage, LocationStore locations, PlaceLocateUseCase locator) {
        this.coverage = coverage;
        this.locations = locations;
        this.locator = locator;
    }

    @Override
    public Optional<CoveringFranchise> operatorOf(String tenantId, String applicationCode, String locationId, Double lat, Double lng) {
        String tenant = requireText(tenantId, "Organization");
        String application = requireText(applicationCode, "Application");
        String place = locationId == null || locationId.isBlank() ? null : locationId.trim();
        boolean point = lat != null && lng != null;
        if ((lat == null) != (lng == null)) {
            throw FranchiseException.invalid("Give both lat and lng, or neither");
        }
        if (place == null && !point) {
            throw FranchiseException.invalid("Place is required (a locationId, or lat and lng)");
        }
        boolean placeUsable = place != null && locations.usable(place);
        if (point && locator != null) {
            Optional<LocatedPlace> located = locator.locate(tenant, lat, lng, placeUsable ? place : null);
            if (located.isPresent()) {
                Optional<CoveringFranchise> covering = coverage.coveringFranchise(tenant, application, located.get().locationId());
                if (covering.isPresent()) {
                    return covering;
                }
            }
        }
        if (!placeUsable) {
            return Optional.empty();
        }
        return coverage.coveringFranchise(tenant, application, place);
    }

    private static String requireText(String value, String what) {
        if (value == null || value.isBlank()) {
            throw FranchiseException.invalid(what + " is required");
        }
        return value.trim();
    }
}
