package com.railcab.franchise.adapter.out.nms;

/** Wire values of the messages sent through NMS; the template variable names must match the NMS templates. */
final class NmsConstants {

    /** Origin sent to NMS so franchise messages show their source in the communication log. */
    static final String SOURCE_SERVICE = "franchise";

    /** NMS endpoint that accepts a notification request. */
    static final String NOTIFY_PATH = "/api/v1/nms/notify";

    /** Header carrying NMS's internal API key, sent only when a key is configured. */
    static final String API_KEY_HEADER = "X-NMS-API-Key";

    /** First segment of every message id (NMS's idempotency key). */
    static final String MESSAGE_ID_PREFIX = "franchise";

    /** What the messages are about, for the origin. */
    static final String ENTITY_TYPE_FRANCHISE = "FRANCHISE";

    static final String EVENT_FRANCHISE_WELCOME = "FRANCHISE_WELCOME";
    static final String EVENT_FRANCHISE_AGENT_REQUEST = "FRANCHISE_AGENT_REQUEST";
    static final String EVENT_FRANCHISE_DEMAND_THRESHOLD = "FRANCHISE_DEMAND_THRESHOLD";

    /** A driver's paid subscription period ends tomorrow (in-app and push to the driver). */
    static final String EVENT_DRIVER_SUBSCRIPTION_REMINDER = "DRIVER_SUBSCRIPTION_REMINDER";
    /** The reminder is about a driver subscription. */
    static final String ENTITY_TYPE_DRIVER_SUBSCRIPTION = "DRIVER_SUBSCRIPTION";
    /** The channels the reminder goes out on. */
    static final java.util.List<String> DRIVER_REMINDER_CHANNELS = java.util.List.of("IN_APP", "FCM_PUSH");
    static final String VAR_PLAN_NAME = "planName";
    static final String VAR_PERIOD_END = "periodEnd";
    static final String VAR_PRICE = "price";
    static final String VAR_CURRENCY = "currency";
    static final String VAR_AUTO_RENEW = "autoRenew";

    /** The demand alert is about a place. */
    static final String ENTITY_TYPE_LOCATION = "LOCATION";
    /** Where the demand alert links to, after the sign-in page address. */
    static final String DEMAND_PLANNING_PATH = "/access-management/franchise-demand";

    static final String VAR_PERSON_NAME = "personName";
    static final String VAR_ROLE_LABEL = "roleLabel";
    static final String VAR_FRANCHISE_CODE = "franchiseCode";
    static final String VAR_APPLICATIONS = "applications";
    static final String VAR_PORTAL_URL = "portalUrl";
    static final String VAR_SIGN_IN_DETAILS = "signInDetails";
    static final String VAR_OWNER_NAME = "ownerName";
    static final String VAR_OWNER_EMAIL = "ownerEmail";
    static final String VAR_APPLICATION_NAME = "applicationName";
    static final String VAR_REQUESTED_AGENTS = "requestedAgents";
    static final String VAR_CURRENT_LIMIT = "currentLimit";
    static final String VAR_NOTE = "note";
    static final String VAR_PLACE_NAME = "placeName";
    static final String VAR_PLACE_CODE = "placeCode";
    static final String VAR_PLACE_TYPE = "placeType";
    static final String VAR_VOTES = "votes";
    static final String VAR_WINDOW_DAYS = "windowDays";
    static final String VAR_THRESHOLD = "threshold";

    /** What the welcome calls the person. */
    static final String ROLE_LABEL_OWNER = "owner";
    static final String ROLE_LABEL_AGENT = "agent";

    /** MDC key of the correlation id. */
    static final String CORRELATION_MDC_KEY = "correlationId";

    private NmsConstants() {
    }
}
