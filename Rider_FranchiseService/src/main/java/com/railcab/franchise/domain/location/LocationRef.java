package com.railcab.franchise.domain.location;

/** A short reference to a place: enough to show it in a path such as state &gt; district &gt; city. */
public record LocationRef(String id, LocationType type, LocationLevel level, String code, String name) {

    public LocationRef(String id, LocationType type, String code, String name) {
        this(id, type, type.level(), code, name);
    }

    public static LocationRef of(Location location) {
        return new LocationRef(location.id(), location.type(), location.code(), location.name());
    }
}
