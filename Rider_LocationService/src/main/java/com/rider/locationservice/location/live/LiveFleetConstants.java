package com.rider.locationservice.location.live;

/** Fixed limits of the admin live-fleet read endpoint. */
public final class LiveFleetConstants {

    private LiveFleetConstants() {
    }

    /** Page size used when the caller sends none. */
    public static final int DEFAULT_PAGE_SIZE = 200;

    /** Hard cap on the page size; one map view never needs more markers than this per request. */
    public static final int MAX_PAGE_SIZE = 500;

    /** A driver counts as live when its last ping is at most this many seconds old (default). */
    public static final int DEFAULT_ACTIVE_WITHIN_SECONDS = 120;

    /** Upper bound on the activity window a caller may ask for. */
    public static final int MAX_ACTIVE_WITHIN_SECONDS = 900;

    /**
     * Upper bound on the active drivers examined for a caller limited to one organization: positions carry their
     * organization, so such a caller's page is filtered in memory from this many most-recent drivers.
     */
    public static final int MAX_TENANT_SCAN = 5000;

    /** Request parameter names. */
    public static final String PARAM_PAGE = "page";
    public static final String PARAM_SIZE = "size";
    public static final String PARAM_ACTIVE_WITHIN = "activeWithinSeconds";
}
