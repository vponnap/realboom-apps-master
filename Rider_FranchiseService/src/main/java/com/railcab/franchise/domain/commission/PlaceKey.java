package com.railcab.franchise.domain.commission;

import com.railcab.franchise.domain.location.LocationType;

/**
 * The kind and country of the place a franchise covers for one application: what the place-type tier of commission plans looks at.
 *
 * @param type        the type of the place (state, district, city ...)
 * @param countryCode the two-letter country of the place
 */
public record PlaceKey(LocationType type, String countryCode) {
}
