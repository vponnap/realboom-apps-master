package com.railcab.franchise.domain;

/**
 * An ACTIVE franchise that already holds a place overlapping the one being claimed, for the same application: the place itself,
 * a place that contains it, or a place inside it.
 *
 * @param franchiseCode the franchise that holds the place
 * @param placeName     the name of the place it holds (not necessarily the one being claimed)
 * @param relation      how the held place relates to the one being claimed
 */
public record PlaceHold(String franchiseCode, String placeName, Relation relation) {

    /** How the place a franchise holds relates to the place being claimed. */
    public enum Relation {
        /** The very same place. */
        SAME,
        /** The held place contains the claimed one (a state held, a district claimed). */
        CONTAINS_CLAIMED,
        /** The held place lies inside the claimed one (a district held, the state claimed). */
        INSIDE_CLAIMED
    }
}
