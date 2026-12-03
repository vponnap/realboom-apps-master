package com.rider.paymentservice.config;

/** Fixed paths and names of the outbound clients built in {@link RestClientConfig}. */
public final class RestClientConstants {

    /** Base path of the Rider_RideService API. */
    public static final String RIDE_API_PATH = "/api/v1/ride";
    /** Rider_RideService's internal fare split of a finished ride (outside {@link #RIDE_API_PATH}). */
    public static final String RIDE_SPLIT_PATH = "/api/v1/internal/rides/{rideId}/split";
    /** Resilient-caller name of Rider_RideService. */
    public static final String RIDE_SERVICE_NAME = "ride-service";

    private RestClientConstants() {
    }
}
