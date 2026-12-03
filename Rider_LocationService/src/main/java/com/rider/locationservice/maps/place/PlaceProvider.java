package com.rider.locationservice.maps.place;

import com.rider.locationservice.maps.dto.PlaceSuggestion;

import java.util.List;

/**
 * A backend that can turn typed text into place suggestions and a coordinate into a place. Implementations are Spring
 * components that name themselves with {@link #key()} ("photon", "google") and are selected at startup by
 * {@link PlaceProviderConfig} from {@code rider.maps.place-provider}, the same way {@code RouteProvider} is for routing.
 * Neither method throws for a provider problem: a search degrades to an empty list and a reverse lookup to the
 * coordinates as the label.
 */
public interface PlaceProvider {

    /** The value of {@code rider.maps.place-provider} that selects this provider. */
    String key();

    /** Suggestions for {@code query} (already at least the minimum length), nearest to the point when one is given. */
    List<PlaceSuggestion> search(String query, Double latitude, Double longitude);

    /** The place at a point (coordinates already validated). */
    PlaceSuggestion reverse(Double latitude, Double longitude);
}
