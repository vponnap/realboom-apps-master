package com.rider.locationservice.geo;

import java.time.Duration;
import java.util.Map;

/** Fixed values of the H3 geo index and the GPS noise filter. */
public final class GeoConstants {

    /** Mean Earth radius used by the haversine distance. */
    public static final double EARTH_RADIUS_KM = 6371.0;

    /** Lifetime of a driver's filter anchor (last filtered position). */
    public static final Duration FILTER_ANCHOR_TTL = Duration.ofMinutes(30);

    /** Lifetime of an H3 cell membership set and a driver's cell pointer. */
    public static final Duration CELL_TTL = Duration.ofHours(24);

    /**
     * Average hexagon edge length (km) per H3 resolution, used only to size the k-ring search radius,
     * not for exact geometry.
     */
    public static final Map<Integer, Double> AVG_EDGE_KM_BY_RESOLUTION = Map.of(
            4, 22.606,
            5, 8.544,
            6, 3.229,
            7, 1.221,
            8, 0.461,
            9, 0.174
    );

    /** Edge length used for a resolution missing from {@link #AVG_EDGE_KM_BY_RESOLUTION} (resolution 7). */
    public static final double DEFAULT_EDGE_KM = 1.221;

    private GeoConstants() {
    }
}
