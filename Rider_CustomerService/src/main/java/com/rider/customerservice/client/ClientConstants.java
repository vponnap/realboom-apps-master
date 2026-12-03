package com.rider.customerservice.client;

/** Fixed request paths and values of the outbound clients to sibling services. */
public final class ClientConstants {

    private ClientConstants() {
    }

    /** Rider_AuditService internal ingest endpoint (service-token protected). */
    public static final String AUDIT_INGEST_PATH = "/api/v1/audit/internal/events";

    /** Rider_DMS paths, relative to the configured DMS base URL. */
    public static final String DMS_DOCUMENTS_PATH = "/documents";
    public static final String DMS_DOCUMENTS_METADATA_PATH = "/documents/metadata";
    /** DMS category under which customer profile photos are stored. */
    public static final String DMS_PROFILE_PHOTO_CATEGORY = "customer-profile-photo";
    /** File name sent to DMS when the upload carries none. */
    public static final String DMS_DEFAULT_UPLOAD_FILENAME = "upload";

    /** Rider_RideService paths, relative to the configured ride base URL. */
    public static final String RIDE_BY_ID_PATH = "/rides/{rideId}";
    public static final String RIDE_ACTIVE_PATH = "/rides/active";

    /** Rider_WalletService internal API, relative to the configured wallet base URL (service token only). */
    public static final String WALLET_GRANTS_PATH = "/grants";
    public static final String WALLET_BALANCE_PATH = "/users/{userId}/balance";
    /** Rider_FranchiseService (base URL ends in /api/v1/franchise/internal): detach a deleted account from its demand votes. */
    public static final String FRANCHISE_DEMAND_ERASURE_PATH = "/demand-votes/erasures";
    public static final String FRANCHISE_DOWNSTREAM = "franchise-service";
    public static final String REQUEST_OBJECT_FIELD = "requestObject";
    public static final String USER_ID_FIELD = "userId";
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    public static final String SERVICE_NAME_HEADER = "X-Rider-Service-Name";
    public static final String SERVICE_NAME = "rider-customer-service";
    public static final String WALLET_ERROR_CODE_FIELD = "errorCode";

    /** Rider_UAM path returning the caller's own account, relative to the configured UAM base URL. */
    public static final String UAM_CURRENT_USER_PATH = "/users/me";
}
