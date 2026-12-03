package com.rider.dispatchservice.client;

/** Fixed request paths and values of the outbound clients to sibling services. */
public final class ClientConstants {

    private ClientConstants() {
    }

    /** API roots appended to the configured service URLs. */
    public static final String LOCATION_API_BASE = "/api/v1";
    public static final String RIDE_API_BASE = "/api/v1/ride";
    public static final String CONFIG_API_BASE = "/api/v1/config";
    public static final String PRICING_API_BASE = "/api/v1";

    /** Rider_LocationService path, relative to {@link #LOCATION_API_BASE}. */
    public static final String LOCATION_NEARBY_DRIVERS_PATH = "/internal/location/drivers/nearby";

    /** Rider_RideService paths, relative to {@link #RIDE_API_BASE}. */
    public static final String RIDE_BY_ID_PATH = "/rides/{rideId}";
    public static final String RIDE_ASSIGN_DRIVER_PATH = "/rides/{rideId}/assign-driver";
    public static final String RIDE_ACCEPT_PATH = "/rides/{rideId}/accept";

    /** Rider_PricingService internal geo-zone list (service token), relative to {@link #PRICING_API_BASE}. */
    public static final String PRICING_GEO_ZONES_PATH = "/internal/pricing/geo-zones";
    public static final String PRICING_CITY_CODE_PARAM = "cityCode";
    /** Name of the Pricing downstream in resilience logs and {@code DownstreamUnavailableException}. */
    public static final String PRICING_DOWNSTREAM = "pricing-service";

    /** Rider_FranchiseService API root, appended to the configured Franchise URL. */
    public static final String FRANCHISE_API_BASE = "/api/v1/franchise";
    /** A driver's subscription status (service token), relative to {@link #FRANCHISE_API_BASE}; path variable: the driver's user id. */
    public static final String FRANCHISE_SUBSCRIPTION_STATUS_PATH = "/internal/drivers/{userId}/subscription-status";
    public static final String FRANCHISE_TENANT_PARAM = "tenantId";
    /** Name of the Franchise downstream in resilience logs and {@code DownstreamUnavailableException}. */
    public static final String FRANCHISE_DOWNSTREAM = "franchise-service";

    /** Rider_DMS paths, relative to the configured DMS base URL. */
    public static final String DMS_DOCUMENTS_PATH = "/documents";
    public static final String DMS_DOCUMENTS_METADATA_PATH = "/documents/metadata";
    /** File name sent to DMS when the upload carries none. */
    public static final String DMS_DEFAULT_UPLOAD_FILENAME = "upload";
}
