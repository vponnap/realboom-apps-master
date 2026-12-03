package com.railcab.franchise.domain.location;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The closed set of place types, each in one {@link LocationLevel}, with the types a place of it may sit under. To add a type, add
 * a constant here (level, rank, allowed parents); nothing else in the model changes.
 *
 * <p>The {@code rank} is the depth of the type in the hierarchy. Every allowed parent has a strictly lower rank than its child, so
 * a chain of places can never loop and a parent can always be written before its children.
 */
public enum LocationType {
    STATE(LocationLevel.REGION, 0),
    DISTRICT(LocationLevel.REGION, 1),
    CITY(LocationLevel.URBAN, 2),
    MUNICIPALITY(LocationLevel.URBAN, 2),
    TOWN(LocationLevel.URBAN, 2),
    MANDAL(LocationLevel.LOCAL, 2),
    WARD(LocationLevel.LOCAL, 3),
    VILLAGE(LocationLevel.LOCAL, 3),
    /** A postal code area (in India, a six-digit pincode): the finest place a franchise can cover. */
    PINCODE(LocationLevel.LOCAL, 4);

    private final LocationLevel level;
    private final int rank;

    LocationType(LocationLevel level, int rank) {
        this.level = level;
        this.rank = rank;
    }

    public LocationLevel level() {
        return level;
    }

    public int rank() {
        return rank;
    }

    /** The types a place of this type may have as its parent; empty for a state, which sits directly under its country. */
    public Set<LocationType> allowedParents() {
        return switch (this) {
            case STATE -> EnumSet.noneOf(LocationType.class);
            case DISTRICT -> EnumSet.of(STATE);
            case CITY, MUNICIPALITY, TOWN -> EnumSet.of(DISTRICT, STATE);
            case MANDAL -> EnumSet.of(DISTRICT);
            case WARD -> EnumSet.of(CITY, MUNICIPALITY, TOWN, DISTRICT);
            case VILLAGE -> EnumSet.of(MANDAL, CITY, MUNICIPALITY, TOWN, DISTRICT);
            case PINCODE -> EnumSet.of(WARD, VILLAGE, MANDAL, CITY, MUNICIPALITY, TOWN, DISTRICT);
        };
    }

    /** True when a place of {@code parent} type may be the direct parent of a place of this type. */
    public boolean acceptsParent(LocationType parent) {
        return allowedParents().contains(parent);
    }

    /** True when a place of {@code ancestor} type can appear anywhere above a place of this type (parent, grandparent, ...). */
    public boolean hasAncestorType(LocationType ancestor) {
        for (LocationType parent : allowedParents()) {
            if (parent == ancestor || parent.hasAncestorType(ancestor)) {
                return true;
            }
        }
        return false;
    }

    /** The type named {@code value} (case-insensitive), or empty when it is blank or unknown. */
    public static Optional<LocationType> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(value.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
