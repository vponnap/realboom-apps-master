package com.rider.dispatchservice.dispatch.service;

/** Fixed values used by the dispatch engine. */
public final class DispatchConstants {

    /** Search radii in km, tried in order when the request does not pin a radius. */
    public static final double[] SEARCH_RADII_KM = {5.0, 10.0, 20.0};

    /**
     * Catalogue defaults of the city/radius settings (Rider_ConfigService {@code config-definitions.json}). Each is
     * the fallback passed to the config client, so "Config down" or "live config off" behaves as before.
     */
    public static final String DEFAULT_SEARCH_RADII_KM_JSON = "[5.0, 10.0, 20.0]";
    public static final String DEFAULT_SEARCH_RADII_KM_BY_VEHICLE_TYPE_JSON = "{}";
    public static final double DEFAULT_MAX_PICKUP_DISTANCE_KM = 20.0;
    public static final boolean DEFAULT_RESTRICT_TO_CITY_DRIVERS = false;
    /** 0 switches the pickup-ETA check off. */
    public static final int DEFAULT_MAX_PICKUP_ETA_MINUTES = 0;
    public static final double DEFAULT_AVG_PICKUP_SPEED_KMPH = 20.0;
    public static final boolean DEFAULT_AIRPORT_QUEUE_ENABLED = false;

    /** Rules a radius-step list must meet (same as Config's validation of the setting): 1..6 ascending numbers in [0.5, 50]. */
    public static final int RADIUS_STEPS_MIN_COUNT = 1;
    public static final int RADIUS_STEPS_MAX_COUNT = 6;
    public static final double RADIUS_STEP_MIN_KM = 0.5;
    public static final double RADIUS_STEP_MAX_KM = 50.0;

    public static final double MINUTES_PER_HOUR = 60.0;

    /** Longest operating-city code stored on a search ({@code dispatch_search.city_code varchar(20)}). */
    public static final int CITY_CODE_MAX_LENGTH = 20;

    /** Pricing geo zones (airport queue) are cached this long per organization and city. */
    public static final java.time.Duration GEO_ZONE_CACHE_TTL = java.time.Duration.ofSeconds(60);
    /** Most (organization, city) entries kept in the geo-zone cache; the least recently used is dropped. */
    public static final int GEO_ZONE_CACHE_MAX_ENTRIES = 1000;
    /** A zone boundary needs at least this many valid points to be used. */
    public static final int MIN_ZONE_POLYGON_POINTS = 3;

    /** Ride status in which a ride is still looking for a driver. */
    public static final String RIDE_STATUS_SEARCHING = "SEARCHING";

    /** Ride status once a driver has been assigned but has not yet been marked accepted. */
    public static final String RIDE_STATUS_DRIVER_ASSIGNED = "DRIVER_ASSIGNED";

    /** Kafka topic Rider_RideService publishes every ride status change on. */
    public static final String RIDE_LIFECYCLE_TOPIC = "ride-lifecycle";

    /**
     * Ride statuses after which the assigned driver is free again: the trip is over (or the ride never
     * happened), so a driver still BUSY on it must be put back to AVAILABLE.
     */
    public static final java.util.Set<String> RIDE_STATUSES_RELEASING_DRIVER = java.util.Set.of(
            "RIDE_COMPLETED", "PAYMENT_PENDING", "PAYMENT_COMPLETED", "CLOSED", "CANCELLED", "EXPIRED", "NO_DRIVER");

    /** NMS event used to tell a driver about a new offer (existing behaviour). */
    public static final String OFFER_NOTIFICATION_EVENT = "DRIVER_ASSIGNED";

    /** Origin sent to NMS so notifications from this service are traceable in the communication log. */
    public static final String NMS_SOURCE_SERVICE = "rider-dispatch";
    public static final String NMS_ENTITY_TYPE_RIDE = "RIDE";

    /** Reason stored on the WITHDRAWN event when another driver won the ride. */
    public static final String WITHDRAWN_REASON_ACCEPTED_BY_OTHER = "ACCEPTED_BY_OTHER_DRIVER";

    /** Reason stored on the WITHDRAWN event when the ride ended (customer cancelled, expired, no driver) before an answer. */
    public static final String WITHDRAWN_REASON_RIDE_ENDED = "RIDE_ENDED";

    /**
     * Live driver-offer relay. Rider_RideService OWNS this contract (WebSocketRelayPublisher /
     * WebSocketRelayListener): channel name and envelope {"destination","payloadJson"} must match it.
     */
    public static final String WS_RELAY_CHANNEL = "ride-ws-relay";
    public static final String WS_ENVELOPE_DESTINATION = "destination";
    public static final String WS_ENVELOPE_PAYLOAD_JSON = "payloadJson";
    public static final String WS_DRIVER_OFFERS_DESTINATION_PREFIX = "/topic/drivers/";
    public static final String WS_DRIVER_OFFERS_DESTINATION_SUFFIX = "/offers";

    /** Event names the driver app understands on its offers topic; do not rename. */
    public static final String WS_EVENT_RIDE_OFFER = "ride_offer";
    public static final String WS_EVENT_RIDE_TAKEN = "ride_taken";
    public static final String WS_EVENT_RIDE_CANCELLED_BY_USER = "ride_cancelled_by_user";
    /** The driver's offer timed out unanswered (sweeper); the app closes the offer and the ride goes to the next driver. */
    public static final String WS_EVENT_OFFER_EXPIRED = "offer_expired";

    /**
     * Offer window fields on the live offer, the offer-expired frame, the pending-offer answer and the offer push
     * variables: the time-to-live in seconds and the ISO-8601 UTC instant the offer closes.
     */
    public static final String OFFER_FIELD_TTL_SECONDS = "offerTtlSeconds";
    public static final String OFFER_FIELD_EXPIRES_AT = "expiresAt";
    /** Push variable name of the offer's closing instant (a template variable, so not named like a frame field). */
    public static final String OFFER_VARIABLE_EXPIRES_AT = "offerExpiresAt";

    /** Base paths of the dispatch API. */
    public static final String DISPATCH_API_PATH = "/api/v1/dispatch";
    public static final String PENDING_OFFERS_API_PATH = DISPATCH_API_PATH + "/offers/pending";

    /**
     * Driver acceptance rate: Redis-backed exponential moving average, ported verbatim from the
     * monolith. A driver with no history scores the neutral rate; each outcome gets the EMA weight.
     */
    public static final String ACCEPTANCE_RATE_KEY_PREFIX = "driver:acceptance-rate:";
    public static final double NEUTRAL_ACCEPTANCE_RATE = 0.5;
    public static final double ACCEPTANCE_RATE_EMA_WEIGHT = 0.1;
    public static final java.time.Duration ACCEPTANCE_RATE_TTL = java.time.Duration.ofDays(30);

    /** Mean Earth radius used by the haversine fallback distance. */
    public static final double EARTH_RADIUS_KM = 6371.0;
    /** Candidate distances are rounded to two decimals (value * factor, rounded, / factor). */
    public static final double DISTANCE_ROUNDING_FACTOR = 100.0;

    /**
     * When Location's answer was cut at the candidate limit and too few eligible drivers were left, the limit is
     * multiplied by this factor and Location asked again, at most this many asks per radius in all.
     */
    public static final int CANDIDATE_LIMIT_GROWTH_FACTOR = 4;
    public static final int CANDIDATE_LIMIT_MAX_ASKS = 4;

    /** ShedLock name of the offer-timeout sweep (a stored row name; do not change). */
    public static final String OFFER_TIMEOUT_LOCK_NAME = "dispatch-offer-timeout";

    private DispatchConstants() {
    }
}
