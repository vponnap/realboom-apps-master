package com.rider.pricingservice.security;

/**
 * Fixed names used by the security package: the caller's organization, the request principal,
 * the inbound authentication headers and the fare-quote token claims.
 */
public final class TenantConstants {

    /** Header the admin API forwards; honoured only on service-token calls. */
    public static final String TENANT_HEADER = "X-Tenant-Id";
    /** JWT claim holding the session's organization. */
    public static final String TENANT_CLAIM = "tenantId";
    /** Request attribute holding the {@link AuthPrincipal}. */
    public static final String PRINCIPAL_ATTRIBUTE = "authPrincipal";
    /** Role of the backend service caller. */
    public static final String SERVICE_ROLE = "SERVICE";
    /** Role of an end customer. */
    public static final String CUSTOMER_ROLE = "CUSTOMER";
    /** Role of a driver. */
    public static final String DRIVER_ROLE = "DRIVER";
    /** JWT claim holding the caller's role. */
    public static final String ROLE_CLAIM = "role";

    /** Header carrying the shared service-to-service credential. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** Path prefix of the service-to-service endpoints. */
    public static final String INTERNAL_PATH_PREFIX = "/api/v1/internal";
    /** User id given to the principal of a verified service-token call. */
    public static final String INTERNAL_SERVICE_USER_ID = "internal-service";
    /** Header carrying the end-user bearer token. */
    public static final String AUTHORIZATION_HEADER = "Authorization";
    /** Scheme prefix of the bearer token in {@link #AUTHORIZATION_HEADER}. */
    public static final String BEARER_PREFIX = "Bearer ";

    /** Fare-quote token claim: vehicle type the quote was made for. */
    public static final String CLAIM_VEHICLE_TYPE = "vehicleType";
    /** Fare-quote token claim: quoted distance in km. */
    public static final String CLAIM_DISTANCE_KM = "distanceKm";
    /** Fare-quote token claim: quoted fare amount. */
    public static final String CLAIM_FARE_AMOUNT = "fareAmount";
    /** Fare-quote token claim: surge multiplier applied to the quote. */
    public static final String CLAIM_SURGE_MULTIPLIER = "surgeMultiplier";
    /** Fare-quote token claim: pickup latitude. */
    public static final String CLAIM_PICKUP_LAT = "pickupLat";
    /** Fare-quote token claim: pickup longitude. */
    public static final String CLAIM_PICKUP_LNG = "pickupLng";
    /** Fare-quote token claim: city the fare was priced for (absent when none). */
    public static final String CLAIM_CITY_CODE = "cityCode";
    /** Fare-quote token claim: pickup-zone fee included in the fare. */
    public static final String CLAIM_ZONE_PICKUP_FEE = "zonePickupFee";
    /** Fare-quote token claim: drop-zone fee included in the fare. */
    public static final String CLAIM_ZONE_DROP_FEE = "zoneDropFee";
    /** Fare-quote token claim: outside-area fee included in the fare. */
    public static final String CLAIM_OUTSIDE_AREA_FEE = "outsideAreaFee";
    /**
     * Allowed pickup drift (degrees, about 100 m) between the quote and the booking: generous enough for GPS
     * jitter, tight enough that a token cannot be reused for a materially different trip.
     */
    public static final double COORDINATE_TOLERANCE_DEGREES = 0.001;

    private TenantConstants() {
    }
}
