package com.railcab.franchise.domain.location;

/**
 * What a location list is narrowed by; every field is optional.
 *
 * @param parentId only the direct children of this place
 * @param active   true: only active places; false: only inactive; null: both
 * @param usable   true: only places that are active and whose every ancestor is active (what a picker shows)
 * @param text     part of the name or code, any case
 */
public record LocationFilter(String countryCode, LocationType type, LocationLevel level, String parentId, Boolean active, boolean usable,
                             String text) {

    public static LocationFilter none() {
        return new LocationFilter(null, null, null, null, null, false, null);
    }
}
