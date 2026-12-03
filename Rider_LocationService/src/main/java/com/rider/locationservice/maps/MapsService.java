package com.rider.locationservice.maps;

import com.rider.locationservice.maps.dto.PlaceSuggestion;
import com.rider.locationservice.maps.dto.RouteResponse;
import com.rider.locationservice.maps.place.PlaceProvider;
import com.rider.locationservice.maps.route.RouteProvider;
import com.rider.locationservice.maps.route.RouteSummaryCache;
import com.rider.locationservice.shared.exception.LocationServiceException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Geocoding/routing facade. It validates the input and delegates: place search and reverse geocoding to the configured
 * {@link PlaceProvider} ({@code rider.maps.place-provider}: Photon or Google) and routing to the configured
 * {@link RouteProvider} ({@code rider.maps.route-provider}: OSRM or Google). Each provider owns its request building,
 * response parsing and degraded behaviour.
 */
@Service
public class MapsService implements IMapsService {

    private final PlaceProvider activePlaceProvider;
    private final RouteProvider activeRouteProvider;
    private final RouteSummaryCache routeSummaryCache;

    public MapsService(PlaceProvider activePlaceProvider, RouteProvider activeRouteProvider,
                       RouteSummaryCache routeSummaryCache) {
        this.activePlaceProvider = activePlaceProvider;
        this.activeRouteProvider = activeRouteProvider;
        this.routeSummaryCache = routeSummaryCache;
    }

    @Override
    public List<PlaceSuggestion> searchPlaces(String query, Double latitude, Double longitude) {
        if (query == null || query.isBlank() || query.trim().length() < MapsConstants.MIN_SEARCH_QUERY_LENGTH) {
            return List.of();
        }
        return activePlaceProvider.search(query, latitude, longitude);
    }

    @Override
    public RouteResponse route(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng) {
        validateCoordinate("pickup", pickupLat, pickupLng);
        validateCoordinate("drop", dropLat, dropLng);
        return activeRouteProvider.route(pickupLat, pickupLng, dropLat, dropLng);
    }

    /**
     * Distance and duration only (empty geometry), for callers that price a ride: the provider is asked for no
     * geometry, and provider answers are cached per rounded pickup/drop pair (see {@link RouteSummaryCache}).
     */
    @Override
    public RouteResponse routeSummary(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng) {
        validateCoordinate("pickup", pickupLat, pickupLng);
        validateCoordinate("drop", dropLat, dropLng);
        return routeSummaryCache.find(pickupLat, pickupLng, dropLat, dropLng).orElseGet(() -> {
            RouteResponse route = activeRouteProvider.route(pickupLat, pickupLng, dropLat, dropLng, false);
            routeSummaryCache.put(pickupLat, pickupLng, dropLat, dropLng, route);
            return route;
        });
    }

    @Override
    public PlaceSuggestion reverseGeocode(Double latitude, Double longitude) {
        validateCoordinate("location", latitude, longitude);
        return activePlaceProvider.reverse(latitude, longitude);
    }

    private void validateCoordinate(String label, Double lat, Double lng) {
        if (lat == null || lng == null) {
            throw new LocationServiceException(label + " latitude and longitude are required");
        }
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw new LocationServiceException(label + " coordinates are invalid");
        }
    }
}
