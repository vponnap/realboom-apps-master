package com.rider.locationservice.maps;

import com.rider.locationservice.maps.dto.PlaceSuggestion;
import com.rider.locationservice.maps.dto.RouteResponse;

import java.util.List;

public interface IMapsService {
    List<PlaceSuggestion> searchPlaces(String query, Double latitude, Double longitude);
    RouteResponse route(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng);
    /** Distance and duration only, with an empty geometry; may be served from the route cache. */
    RouteResponse routeSummary(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng);
    PlaceSuggestion reverseGeocode(Double latitude, Double longitude);
}
