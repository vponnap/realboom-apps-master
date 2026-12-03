package com.railcab.franchise.domain.demand;

/**
 * The place an app would ask for service in, and whether a franchise already covers it there for the application. An app shows
 * the "ask for service here" prompt only for a found place that is not covered.
 *
 * @param found                 whether a place was found for the point or the city
 * @param coveringFranchiseCode the code of the active franchise covering the place (or a place above it); null when none does
 */
public record DemandPlace(boolean found, String locationId, String code, String name, String type, String coveringFranchiseCode) {

    /** No place for the point or the city. */
    public static DemandPlace notFound() {
        return new DemandPlace(false, null, null, null, null, null);
    }

    /** True when a franchise covers the place. */
    public boolean covered() {
        return coveringFranchiseCode != null;
    }
}
