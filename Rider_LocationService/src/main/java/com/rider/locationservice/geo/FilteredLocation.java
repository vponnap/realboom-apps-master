package com.rider.locationservice.geo;

/**
 * Result of running a raw GPS ping through {@link LocationFilterService}.
 *
 * @param storeAsAnchor whether this position must be written back as the driver's filter anchor (the filter ran);
 *                      false when the filter is switched off or failed open, in which case the anchor is left as it was
 */
public record FilteredLocation(double latitude, double longitude, boolean storeAsAnchor) {

    /** A position that does not update the filter anchor. */
    public FilteredLocation(double latitude, double longitude) {
        this(latitude, longitude, false);
    }
}
