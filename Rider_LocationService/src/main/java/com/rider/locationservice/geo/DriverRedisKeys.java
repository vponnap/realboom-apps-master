package com.rider.locationservice.geo;

/** Single source of truth for the Redis key prefixes this service owns. */
public final class DriverRedisKeys {
    private DriverRedisKeys() {}

    /** H3 cell membership set key prefix: "driver:h3:{h3CellId}" */
    public static final String H3_CELL_KEY_PREFIX = "driver:h3:";

    /** Per-driver key storing the H3 cell key currently holding the driver's location. */
    public static final String H3_DRIVER_CELL_PREFIX = "driver:h3cell:";

    /** Per-driver last-filtered-position anchor for LocationFilterService: "driver:locfilter:{driverId}" */
    public static final String LOCATION_FILTER_PREFIX = "driver:locfilter:";

    /** Sorted set of driver id scored by last ping (epoch ms): "driver:lastping" */
    public static final String LAST_PING_ZSET = "driver:lastping";

    /** Per-driver last-known-location hash (lat/lng/timestampMs): "driver:loc:{driverId}" */
    public static final String LOC_HASH_PREFIX = "driver:loc:";

    /** Hash field of the last-known-location hash holding the owning organization (absent = none). */
    public static final String LOC_TENANT_FIELD = "tenantId";

    /** Hash fields of a stored position (last-known-location hash and filter anchor). */
    public static final String FIELD_LAT = "lat";
    public static final String FIELD_LNG = "lng";
    public static final String FIELD_TIMESTAMP_MS = "timestampMs";
}
