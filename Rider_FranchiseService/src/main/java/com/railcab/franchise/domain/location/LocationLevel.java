package com.railcab.franchise.domain.location;

/** The three broader categories of places; a plan targets exactly one place, which is at exactly one level. */
public enum LocationLevel {
    /** Level 1: states and districts. */
    REGION(1),
    /** Level 2: cities, municipalities and towns. */
    URBAN(2),
    /** Level 3: wards, mandals (taluks, blocks) and villages. */
    LOCAL(3);

    private final int number;

    LocationLevel(int number) {
        this.number = number;
    }

    /** 1, 2 or 3 for display and ordering. */
    public int number() {
        return number;
    }
}
