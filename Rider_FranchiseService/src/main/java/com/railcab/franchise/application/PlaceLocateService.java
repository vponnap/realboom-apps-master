package com.railcab.franchise.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.demand.PlaceLocator;
import com.railcab.franchise.domain.location.LocatedPlace;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.location.PlaceGeometryStore;
import com.railcab.franchise.domain.location.PlaceGeometryStore.PlaceCandidate;
import com.railcab.franchise.domain.location.PointPlaceResolver;

/**
 * Finds the place of a map point: the city that contains it (the anchor the caller gives, else the organization's operating cities
 * through {@link PlaceLocator}, which reads Rider_ConfigService's cached city list and never throws), then the deepest place below it
 * whose centre and radius cover the point. An anchor that is unknown or switched off is ignored, and the walk then starts at the top.
 * Reads only; places are shared reference data, so nothing here is organization data except which city list is asked.
 */
@Service
public class PlaceLocateService implements PlaceLocateUseCase {

    private final PlaceGeometryStore geometry;
    private final LocationStore locations;
    private final PlaceLocator cities;

    public PlaceLocateService(PlaceGeometryStore geometry, LocationStore locations, PlaceLocator cities) {
        this.geometry = geometry;
        this.locations = locations;
        this.cities = cities;
    }

    @Override
    public Optional<LocatedPlace> locate(String tenantId, double lat, double lng, String anchorId) {
        if (!Double.isFinite(lat) || lat < -90 || lat > 90 || !Double.isFinite(lng) || lng < -180 || lng > 180) {
            throw FranchiseException.invalid("lat must be between -90 and 90 and lng between -180 and 180");
        }
        String anchor = blankToNull(anchorId);
        if (anchor == null && tenantId != null && !tenantId.isBlank() && cities != null) {
            anchor = cities.placeAt(lat, lng, tenantId.trim()).orElse(null);
        }
        List<PlaceCandidate> candidates = geometry.near(lat, lng);
        List<String> ids = new ArrayList<>(candidates.stream().map(PlaceCandidate::id).toList());
        if (anchor != null) {
            ids.add(anchor);
        }
        Map<String, List<Location>> chains = locations.chains(ids);
        Optional<LocatedPlace> found = PointPlaceResolver.resolve(lat, lng, candidates, chains, anchor);
        if (found.isEmpty() && anchor != null) {
            // The anchor is unknown or switched off: a point still finds its place from the centres alone.
            found = PointPlaceResolver.resolve(lat, lng, candidates, chains, null);
        }
        return found;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
