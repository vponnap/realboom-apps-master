package com.rider.dispatchservice.driver;

import java.time.Duration;
import java.util.Set;

/** Fixed values of the driver profile, presence and document feature. */
public final class DriverConstants {

    private DriverConstants() {
    }

    /** Base paths of the driver APIs. */
    public static final String DRIVERS_API_PATH = "/api/v1/dispatch/drivers";
    public static final String INTERNAL_ADMIN_API_PATH = "/api/v1/internal/admin";
    public static final String INTERNAL_DRIVERS_API_PATH = "/api/v1/internal/drivers";
    /** Sub-path (under {@link #DRIVERS_API_PATH}) of a driver's payout bank account. */
    public static final String PAYOUT_ACCOUNT_SUB_PATH = "/{driverId}/payout-account";
    /** Sub-path (under {@link #INTERNAL_DRIVERS_API_PATH}) of a driver's own UPI id, for Rider_RideService. */
    public static final String UPI_ID_SUB_PATH = "/{driverId}/upi-id";

    /** Redis key prefixes and lifetimes of the driver profile cache and the AVAILABLE marker. */
    public static final String AVAILABLE_KEY_PREFIX = "driver:available:";
    public static final String DRIVER_CACHE_KEY_PREFIX = "driver:cache:";
    public static final Duration DRIVER_CACHE_TTL = Duration.ofMinutes(10);
    public static final Duration AVAILABLE_MARKER_TTL = Duration.ofHours(6);
    /** Value stored under the AVAILABLE marker key (only its presence matters). */
    public static final String AVAILABLE_MARKER_VALUE = "1";

    /**
     * Mirrors Rider_DMS's own defaults (railcab.dms.validation.max-file-size-bytes /
     * allowed-content-types) so obviously-bad input is rejected locally with a clear
     * message instead of round-tripping to DMS to find out. DMS still re-validates
     * independently and remains the authority; this is a fast-fail convenience only.
     */
    public static final long MAX_DOCUMENT_SIZE_BYTES = 10L * 1024 * 1024;
    public static final Set<String> ALLOWED_DOCUMENT_CONTENT_TYPES = Set.of(
            "application/pdf", "image/png", "image/jpeg", "image/webp"
    );

    /** Limits of the internal admin lookups. */
    public static final int MAX_BULK_VALUES = 500;
    public static final int MAX_PAGE_SIZE = 100;
}
