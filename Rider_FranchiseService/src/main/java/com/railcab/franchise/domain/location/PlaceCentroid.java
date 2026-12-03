package com.railcab.franchise.domain.location;

import com.railcab.franchise.domain.FranchiseException;

/**
 * The approximate centre of a place and, optionally, its radius in metres. A place has no boundary in the reference, so "a point
 * is in the place" is approximated as "the point is within the radius of the centre" (see {@link PlaceGeometry}).
 *
 * @param radiusM the radius in metres; null uses the default radius of the place's type
 */
public record PlaceCentroid(double lat, double lng, Integer radiusM) {

    /**
     * @throws FranchiseException (INVALID) for a latitude outside -90..90, a longitude outside -180..180, a value that is not a
     *                            finite number, or a radius outside 1..{@link PlaceGeometry#MAX_RADIUS_M}
     */
    public PlaceCentroid {
        if (!Double.isFinite(lat) || lat < -90 || lat > 90) {
            throw FranchiseException.invalid("latitude must be between -90 and 90");
        }
        if (!Double.isFinite(lng) || lng < -180 || lng > 180) {
            throw FranchiseException.invalid("longitude must be between -180 and 180");
        }
        if (radiusM != null && (radiusM < 1 || radiusM > PlaceGeometry.MAX_RADIUS_M)) {
            throw FranchiseException.invalid("radius_m must be between 1 and " + PlaceGeometry.MAX_RADIUS_M + " metres");
        }
    }

    /** The radius a point is matched within: the stored one, or the default of the type. */
    public int effectiveRadius(LocationType type) {
        return radiusM != null ? radiusM : PlaceGeometry.defaultRadius(type);
    }
}
