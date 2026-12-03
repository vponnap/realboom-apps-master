package com.railcab.franchise.domain.location;

import java.util.EnumMap;
import java.util.Map;

/**
 * Distances and default radii of the place-at-a-point approximation. Pure functions, no state.
 *
 * <p>A place's default radius (used when its centroid carries none) is a deliberately generous size for its type, so a point near
 * the edge of a typical place still matches; a stored {@code radius_m} always wins over it.
 */
public final class PlaceGeometry {

    /** Largest radius a place may be given (1000 km). */
    public static final int MAX_RADIUS_M = 1_000_000;

    /** Mean Earth radius used by the haversine distance, in metres. */
    public static final double EARTH_RADIUS_M = 6_371_008.8;

    /** Metres in one degree of latitude (and of longitude at the equator). */
    public static final double METRES_PER_DEGREE = 111_320.0;

    private static final Map<LocationType, Integer> DEFAULT_RADIUS_M = new EnumMap<>(Map.of(
            LocationType.STATE, 400_000,
            LocationType.DISTRICT, 60_000,
            LocationType.CITY, 20_000,
            LocationType.MUNICIPALITY, 10_000,
            LocationType.TOWN, 8_000,
            LocationType.MANDAL, 15_000,
            LocationType.WARD, 2_000,
            LocationType.VILLAGE, 3_000));

    private PlaceGeometry() {
    }

    /** The radius, in metres, a place of this type is matched within when it has no radius of its own. */
    public static int defaultRadius(LocationType type) {
        return DEFAULT_RADIUS_M.get(type);
    }

    /** The default radius of every type (for building the narrowing query). */
    public static Map<LocationType, Integer> defaultRadii() {
        return Map.copyOf(DEFAULT_RADIUS_M);
    }

    /** The great-circle distance between two points, in metres (haversine). */
    public static double distanceMetres(double lat1, double lng1, double lat2, double lng2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dPhi = Math.toRadians(lat2 - lat1);
        double dLambda = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dPhi / 2) * Math.sin(dPhi / 2) + Math.cos(phi1) * Math.cos(phi2) * Math.sin(dLambda / 2) * Math.sin(dLambda / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
