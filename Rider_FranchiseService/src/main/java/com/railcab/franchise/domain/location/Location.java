package com.railcab.franchise.domain.location;

import java.time.Instant;

/**
 * A place of the shared locations reference. Locations are platform-wide reference data: they carry no organization and every
 * organization's plans point at the same rows.
 *
 * @param parent    the place above it (null for a state, or when the parent is not known)
 * @param sortOrder display order among the places with the same parent (then by name)
 * @param version   optimistic-lock counter; an update must quote the version it read
 */
public record Location(String id, String countryCode, LocationType type, String code, String name, LocationRef parent, boolean active,
                       int sortOrder, long version, Instant createdAt, Instant updatedAt) {

    public LocationLevel level() {
        return type.level();
    }

    public String parentId() {
        return parent == null ? null : parent.id();
    }
}
