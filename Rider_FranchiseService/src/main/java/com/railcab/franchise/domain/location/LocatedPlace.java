package com.railcab.franchise.domain.location;

import java.util.List;

/**
 * The place found for a map point.
 *
 * @param path the place's id then each place above it, up to the top (state)
 */
public record LocatedPlace(String locationId, LocationType type, String name, List<String> path) {

    public LocatedPlace {
        path = List.copyOf(path);
    }
}
