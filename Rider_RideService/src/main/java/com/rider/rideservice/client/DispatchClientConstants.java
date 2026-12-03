package com.rider.rideservice.client;

/** Wire constants for calls to Rider_DispatchService. */
public final class DispatchClientConstants {

    /** Driver lookup, relative to the dispatch base URL. */
    public static final String DRIVER_PATH = "/dispatch/drivers/{driverId}";

    /** The driver's own UPI id (service token only), relative to the dispatch base URL (which ends in /api/v1). */
    public static final String DRIVER_UPI_ID_PATH = "/internal/drivers/{driverId}/upi-id";

    /** The organization the internal call acts for (the ride's). */
    public static final String TENANT_HEADER = "X-Tenant-Id";

    /** Field of the internal UPI answer. */
    public static final String UPI_ID_FIELD = "upiId";

    private DispatchClientConstants() {
    }
}
