package com.rider.rideservice.trip;

/**
 * Fixed names of the trip-location checks and the early-drop flow: lifecycle events and metadata keys (queryable
 * history), WebSocket events and NMS event codes (part of the app contract). Never rename them.
 */
public final class TripConstants {

    // ---- state-machine / lifecycle events ----
    public static final String EVENT_EARLY_DROP_REQUESTED = "early_drop_requested";
    public static final String EVENT_EARLY_DROP_ACCEPTED = "early_drop_accepted";
    public static final String EVENT_EARLY_DROP_AUTO_ACCEPTED = "early_drop_auto_accepted";
    public static final String EVENT_EARLY_DROP_DECLINED = "early_drop_declined";
    public static final String EVENT_EARLY_DROP_AUTO_DECLINED = "early_drop_auto_declined";
    /** Lifecycle row (no status change) for an "arrived" refused by the location rules. */
    public static final String EVENT_ARRIVAL_REFUSED = "driver_at_pickup_refused";
    /** Lifecycle row (no status change) for a "complete" refused by the location rules. */
    public static final String EVENT_COMPLETION_REFUSED = "ride_completed_refused";

    // ---- lifecycle metadata keys (contract section 7.2) ----
    public static final String META_DISTANCE_METERS = "distanceMeters";
    public static final String META_RADIUS_METERS = "radiusMeters";
    public static final String META_POSITION_SOURCE = "positionSource";
    public static final String META_POSITION_AGE_SECONDS = "positionAgeSeconds";
    public static final String META_OVERRIDE_REASON = "overrideReason";
    public static final String META_OVERRIDE_NOTE = "overrideNote";
    public static final String META_ACCURACY_METERS = "accuracyMeters";
    public static final String META_ENFORCED = "enforced";
    public static final String META_OUTCOME = "outcome";
    public static final String META_ERROR_CODE = "errorCode";
    public static final String META_REASON = "reason";
    public static final String META_FINAL_FARE = "finalFare";
    public static final String META_EXPIRES_AT = "expiresAt";
    public static final String META_IGNORED_FINAL_FARE = "ignoredDriverFinalFare";
    /** True on the completion row when the ride had no estimate and the fare was re-quoted from Pricing at completion. */
    public static final String META_FARE_REQUOTED = "fareRequoted";

    /** {@code outcome} values in the lifecycle metadata. */
    public static final String OUTCOME_PROCEEDED = "PROCEEDED";
    public static final String OUTCOME_OVERRIDDEN = "OVERRIDDEN";
    public static final String OUTCOME_REFUSED = "REFUSED";

    // ---- WebSocket events on /topic/rides/{rideId} ----
    public static final String WS_EARLY_DROP_REQUESTED = "EARLY_DROP_REQUESTED";
    public static final String WS_EARLY_DROP_ACCEPTED = "EARLY_DROP_ACCEPTED";
    public static final String WS_EARLY_DROP_DECLINED = "EARLY_DROP_DECLINED";
    public static final String WS_EARLY_DROP_AUTO_ACCEPTED = "EARLY_DROP_AUTO_ACCEPTED";
    public static final String WS_EARLY_DROP_AUTO_DECLINED = "EARLY_DROP_AUTO_DECLINED";

    // ---- NMS event codes (origin rider-ride, entity RIDE) ----
    /** To the customer: the driver wants to end the trip here. */
    public static final String NMS_EARLY_DROP_REQUESTED = "EARLY_DROP_REQUESTED";
    /** To the driver: the customer (or the timeout) accepted. */
    public static final String NMS_EARLY_DROP_ACCEPTED = "EARLY_DROP_ACCEPTED";
    /** To the driver: the customer (or the timeout) declined. */
    public static final String NMS_EARLY_DROP_DECLINED = "EARLY_DROP_DECLINED";

    /** Actor role of the customer in the lifecycle log (same value the rest of the service writes). */
    public static final String ACTOR_ROLE_CUSTOMER = "USER";
    public static final String ACTOR_ROLE_DRIVER = "DRIVER";
    public static final String ACTOR_SYSTEM = "SYSTEM";

    /** A position stamped a little in the future (phone clock ahead) is still accepted up to this much. */
    public static final java.time.Duration FIX_CLOCK_SKEW = java.time.Duration.ofSeconds(30);

    /** Message of 409 {@code RIDE_FARE_UNAVAILABLE}: no estimate on the ride and Pricing could not quote one. */
    public static final String MSG_FARE_UNAVAILABLE = "The fare of this ride could not be determined right now. "
            + "Please try again shortly, or contact support to complete the ride.";
    /** Message when cash is confirmed or a wallet ride is settled while the ride has no fare at all. */
    public static final String MSG_NO_FARE_TO_COLLECT = "This ride has no fare to collect yet; an administrator must set it first.";

    /** Most early drops the timeout sweep decides in one run. */
    public static final int EARLY_DROP_SWEEP_BATCH = 100;

    private TripConstants() {
    }
}
