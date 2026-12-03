package com.rider.admin.integration;

import java.time.Duration;

/**
 * Fixed values of the calls this service makes to other Rider services: the service names used in error
 * messages, the downstream API paths, wire header names and batch sizes. Base URLs are configuration, not here.
 */
public final class IntegrationConstants {

    private IntegrationConstants() {
    }

    /* Downstream names shown in error messages. */
    public static final String UAM_SERVICE = "UAM";
    public static final String NMS_SERVICE = "NMS";
    public static final String CUSTOMER_SERVICE = "CustomerService";
    public static final String DISPATCH_SERVICE = "DispatchService";
    public static final String DMS_SERVICE = "DMS";
    public static final String PAYMENT_SERVICE = "PaymentService";
    public static final String PRICING_SERVICE = "PricingService";
    public static final String REGISTRY_SERVICE = "ServiceRegistry";
    public static final String RIDE_SERVICE = "RideService";
    public static final String WORKFLOW_SERVICE = "WorkflowService";
    public static final String ONBOARDING_SERVICE = "OnboardingService";

    /* Envelope of the platform's CommonRequestObject / CommonResponseObject. */
    public static final String REQUEST_OBJECT = "requestObject";
    public static final String RESPONSE_OBJECT = "responseObject";

    /* Wire headers. */
    /** Idempotency key of a money-moving request (refund). */
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    /** Caller id forwarded to DMS. */
    public static final String USER_ID_HEADER = "X-User-Id";
    /** Caller role forwarded to DMS. */
    public static final String USER_ROLE_HEADER = "X-User-Role";
    /** Role this service presents to DMS. */
    public static final String DMS_CALLER_ROLE = "ADMIN";

    /* UAM. */
    public static final String UAM_USERS_PATH = "/users";
    public static final String UAM_USER_PATH = "/users/{id}";
    public static final String UAM_USER_STATUS_PATH = "/users/{id}/status";
    public static final String UAM_USER_BY_KEY_PATH = "/users/{key}";
    public static final String UAM_USER_BY_PHONE_PATH = "/users/by-phone/{key}";
    /** Subject of the short-lived service token minted for UAM calls. */
    public static final String UAM_SERVICE_SUBJECT = "adminapi-service";
    /** Role carried by the service token minted for UAM calls. */
    public static final String UAM_SERVICE_ROLE = "SUPER_ADMIN";
    /** Lifetime of the service token minted for UAM calls. */
    public static final Duration UAM_SERVICE_TOKEN_TTL = Duration.ofMinutes(2);

    /* NMS. */
    public static final String NMS_BROADCASTS_PATH = "/api/v1/nms/broadcasts";
    public static final String NMS_BROADCAST_PATH = NMS_BROADCASTS_PATH + "/{id}";
    public static final String NMS_BROADCAST_CANCEL_PATH = NMS_BROADCAST_PATH + "/cancel";
    public static final String NMS_TEMPLATES_PATH = "/api/v1/nms/templates";
    /** Event-based dispatch to named users (template per channel, origin fields for tracing). */
    public static final String NMS_NOTIFY_PATH = "/api/v1/nms/notify";
    /** Envelope field carrying the dispatch's idempotency key. */
    public static final String NMS_MESSAGE_ID = "messageID";
    /** Header naming the calling service for NMS's origin trace. */
    public static final String NMS_SOURCE_SERVICE_HEADER = "X-Source-Service";

    /* Customer service. */
    public static final String CUSTOMER_DRIVER_RATINGS_PATH = "/api/v1/internal/admin/ratings/drivers";
    public static final int CUSTOMER_MAX_BATCH = 500;

    /* Dispatch service. */
    public static final String DISPATCH_DRIVERS_PATH = "/api/v1/internal/admin/drivers";
    public static final String DISPATCH_DRIVERS_PAGE_PATH = DISPATCH_DRIVERS_PATH + "/page";
    public static final String DISPATCH_DRIVERS_BY_PHONE_PATH = DISPATCH_DRIVERS_PATH + "/by-phone";
    public static final String DISPATCH_DRIVERS_STATS_PATH = DISPATCH_DRIVERS_PATH + "/stats";
    public static final String DISPATCH_DRIVER_EVENTS_SUMMARY_PATH = "/api/v1/internal/admin/driver-events/summary";
    public static final int DISPATCH_MAX_BATCH = 500;

    /* Onboarding service: which accounts finished onboarding (internal, service identity only). */
    public static final String ONBOARDING_APPROVED_SUBJECTS_PATH = "/api/v1/internal/submissions/approved-subjects";
    /** Onboarding type of a driver. */
    public static final String ONBOARDING_DRIVER_TYPE = "DRIVER";
    /** Most account ids the onboarding service answers about in one call. */
    public static final int ONBOARDING_MAX_BATCH = 200;
    /** Subject, claim name and role of the short-lived service token the onboarding service's internal API accepts. */
    public static final String ONBOARDING_SERVICE_SUBJECT = "adminapi-service";
    public static final String ONBOARDING_ROLE_CLAIM = "role";
    public static final String ONBOARDING_SERVICE_ROLE = "SERVICE";
    public static final Duration ONBOARDING_SERVICE_TOKEN_TTL = Duration.ofMinutes(2);
    /** Field of the onboarding service's { status, data, message } envelope carrying the answer. */
    public static final String ONBOARDING_DATA = "data";

    /* DMS. */
    public static final String DMS_DOCUMENT_METADATA_PATH = "/documents/metadata";

    /* Payment service. */
    public static final String PAYMENTS_PATH = "/api/v1/internal/admin/payments";

    /* Pricing service. */
    public static final String PRICING_FARE_CONFIGS_PATH = "/api/v1/internal/admin/fare-configs";
    public static final String PRICING_ACTIVE_FARE_CONFIG_PATH = PRICING_FARE_CONFIGS_PATH + "/active";
    /** Pricing geo zones (internal, service token). */
    public static final String PRICING_GEO_ZONES_PATH = "/api/v1/internal/pricing/geo-zones";
    /** Zones with an active manual surge. */
    public static final String PRICING_ZONE_SURGES_PATH = PRICING_GEO_ZONES_PATH + "/surge-overrides";
    /** One zone's manual surge (PUT sets, DELETE clears). */
    public static final String PRICING_ZONE_SURGE_PATH = PRICING_GEO_ZONES_PATH + "/{zoneId}/surge-override";
    /** Shown when Pricing refuses a zone change for the caller's organization (a shared zone). */
    public static final String PRICING_ZONE_FORBIDDEN_MESSAGE =
            "This zone is shared by every organization and cannot be changed from this organization";

    /* Service registry. */
    public static final String EUREKA_APPS_PATH = "/eureka/apps";

    /* Ride service. */
    public static final String RIDES_PATH = "/api/v1/internal/admin/rides";
    public static final String RIDE_PATH = RIDES_PATH + "/{id}";
    /** Ride counts by status and cancelledBy (aggregate only, organization-scoped). */
    public static final String RIDE_STATUS_COUNTS_PATH = RIDES_PATH + "/status-counts";
    /** Daily ride numbers (requested, completed, cancelled, revenue) for the dashboard trend chart, read from RideService's stored rollup. */
    public static final String RIDE_TREND_PATH = RIDES_PATH + "/trend";
    /** Ops dispute queue of early-drop rides (organization-scoped, newest first, page size max 100). */
    public static final String RIDE_DISPUTES_PATH = RIDES_PATH + "/disputes";
    /** Settles one ride's dispute (PATCH {resolution, finalFare?, note}; actor from X-User-Id). */
    public static final String RIDE_DISPUTE_PATH = RIDE_PATH + "/dispute";
    /** Page size used when reading every ride of a range. */
    public static final int RIDE_MAX_PAGE = 100;

    /* Workflow service. */
    public static final String WORKFLOW_PROCESS_INSTANCES_PATH = "/workflow/processes/{processKey}/instances";
    public static final String WORKFLOW_TASKS_PATH = "/workflow/tasks";
    public static final String WORKFLOW_TASK_COMPLETE_PATH = "/workflow/tasks/{taskId}/complete";
    public static final String WORKFLOW_INSTANCE_PATH = "/workflow/instances/{instanceId}";
}
