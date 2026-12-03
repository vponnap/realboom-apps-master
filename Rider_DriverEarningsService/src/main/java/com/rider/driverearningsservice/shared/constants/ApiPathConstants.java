package com.rider.driverearningsservice.shared.constants;

/** Base paths and HTTP values of this service's API, shared by more than one feature. */
public final class ApiPathConstants {

    private ApiPathConstants() {
    }

    /** Root of the driver earnings, incentive and payout API. */
    public static final String DRIVER_EARNINGS_API_BASE = "/api/v1/driver-earnings";

    /** Retry-After value (seconds) returned when a required downstream service is unavailable. */
    public static final String DOWNSTREAM_RETRY_AFTER_SECONDS = "5";
}
