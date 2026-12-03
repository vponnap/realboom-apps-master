package com.railcab.wallet.adapter.out.nms;

/** Wire constants of the Rider_NMS notify call: path, header and request field names (the NMS request contract). */
final class NmsClientConstants {

    private NmsClientConstants() {
    }

    static final String NOTIFY_PATH = "/api/v1/nms/notify";
    static final String API_KEY_HEADER = "X-NMS-API-Key";
    /** Prefix of the NMS message id; the rest is the alert id, so NMS drops a repeat. */
    static final String MESSAGE_ID_PREFIX = "wallet:alert:";
    /** Trailing slashes stripped from the configured base URL. */
    static final String TRAILING_SLASHES = "/+$";

    // ---- envelope fields ----
    static final String FIELD_MESSAGE_ID = "messageID";
    static final String FIELD_REQUEST_OBJECT = "requestObject";

    // ---- request fields ----
    static final String FIELD_EVENT = "event";
    static final String FIELD_VARIABLES = "variables";
    static final String FIELD_TO_EMAIL = "toEmail";
    static final String FIELD_SOURCE_SERVICE = "sourceService";
    static final String FIELD_EVENT_CODE = "eventCode";
    static final String FIELD_TENANT_ID = "tenantId";

    static final String FIELD_USER_IDS = "userIds";
    static final String FIELD_CORRELATION_ID = "correlationId";
    static final String FIELD_TRIGGERING_USER_ID = "triggeringUserId";
    static final String FIELD_ENTITY_TYPE = "entityType";
    static final String FIELD_ENTITY_ID = "entityId";

    /** Prefix of the NMS message id of a float notice; the rest is the notice's message key. */
    static final String FLOAT_MESSAGE_ID_PREFIX = "wallet:float:";
    /** Entity type stamped on a float notice. */
    static final String ENTITY_FLOAT_ACCOUNT = "WALLET_FLOAT_ACCOUNT";
    /** Most float notices waiting to be sent; more are dropped (best effort). */
    static final int FLOAT_QUEUE_CAPACITY = 200;

    // ---- float template variables ----
    static final String VAR_BALANCE = "balance";
    static final String VAR_THRESHOLD = "threshold";
    static final String VAR_CREDIT_LIMIT = "creditLimit";
    static final String VAR_ATTEMPTED_AMOUNT = "attemptedAmount";

    // ---- template variables ----
    static final String VAR_ALERT_TYPE = "alertType";
    static final String VAR_ALERT_MESSAGE = "alertMessage";
    static final String VAR_APP_CODE = "appCode";
}
