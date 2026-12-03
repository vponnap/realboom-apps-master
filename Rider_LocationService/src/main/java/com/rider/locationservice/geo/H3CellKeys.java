package com.rider.locationservice.geo;

import com.uber.h3core.H3Core;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the Redis keys of H3 cell membership sets, shared by the nearby search ({@link RedisH3GeoIndex}) and the
 * per-ping writer so both always agree on which cell a position falls in.
 */
public final class H3CellKeys {

    private H3CellKeys() {
    }

    /** Key of the membership set of the cell holding the position at {@code resolution}. */
    public static String cellKey(H3Core h3Core, int resolution, double lat, double lng) {
        return DriverRedisKeys.H3_CELL_KEY_PREFIX + h3Core.latLngToCell(lat, lng, resolution);
    }

    /** Keys of every cell within {@code ringSize} rings of the position's cell, the origin cell included. */
    public static List<String> diskKeys(H3Core h3Core, int resolution, double lat, double lng, int ringSize) {
        long origin = h3Core.latLngToCell(lat, lng, resolution);
        List<Long> cells = h3Core.gridDisk(origin, ringSize);
        List<String> keys = new ArrayList<>(cells.size());
        for (long cell : cells) {
            keys.add(DriverRedisKeys.H3_CELL_KEY_PREFIX + cell);
        }
        return keys;
    }

    /** Number of rings that covers {@code radiusKm} at {@code resolution}, plus one ring of margin (hexes are not circles). */
    public static int ringSizeFor(double radiusKm, int resolution) {
        double edgeKm = GeoConstants.AVG_EDGE_KM_BY_RESOLUTION.getOrDefault(resolution, GeoConstants.DEFAULT_EDGE_KM);
        return Math.max(1, (int) Math.ceil(radiusKm / edgeKm) + 1);
    }
}
