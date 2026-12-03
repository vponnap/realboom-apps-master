package com.railcab.franchise.application;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.commission.PlaceKey;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationStore;

/**
 * Finds the place a franchise covers for one application: each application of a franchise has its own place, and the commission of a
 * payment follows the place of the application the payment belongs to.
 */
@Component
public class FranchisePlaceLookup {

    private final FranchiseStore franchises;
    private final LocationStore locations;

    public FranchisePlaceLookup(FranchiseStore franchises, LocationStore locations) {
        this.franchises = franchises;
        this.locations = locations;
    }

    /**
     * @return the type and country of the place the franchise covers for the application; empty when the franchise or the application is
     *         unknown, covers no place, or the place no longer exists
     */
    public Optional<PlaceKey> placeOf(String tenantId, String franchiseId, String applicationCode) {
        if (franchiseId == null || franchiseId.isBlank() || applicationCode == null || applicationCode.isBlank()) {
            return Optional.empty();
        }
        return franchises.find(tenantId, franchiseId).flatMap(f -> f.application(applicationCode)).map(ApplicationView::locationId)
                .flatMap(locations::find).map(FranchisePlaceLookup::key);
    }

    private static PlaceKey key(Location location) {
        return new PlaceKey(location.type(), location.countryCode());
    }
}
