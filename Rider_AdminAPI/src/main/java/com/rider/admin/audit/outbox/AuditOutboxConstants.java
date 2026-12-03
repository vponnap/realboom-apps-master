package com.rider.admin.audit.outbox;

/** Fixed values of the audit outbox (table/collection names, lease row id, metric names). */
public final class AuditOutboxConstants {

    private AuditOutboxConstants() {
    }

    public static final String ENTRY_COLLECTION = "audit_outbox";
    public static final String LEASE_COLLECTION = "audit_outbox_lease";
    public static final String LEASE_ID = "audit-outbox-drain";

    public static final String PROPERTY_PREFIX = "rider.admin.audit.outbox";

    public static final String OVERFLOW_METRIC = "rider.admin.audit.outbox.overflow";
    public static final String ENQUEUE_FAILED_METRIC = "rider.admin.audit.outbox.enqueue.failed";
    public static final String EXPIRED_METRIC = "rider.admin.audit.outbox.expired";
    public static final String DELIVERED_METRIC = "rider.admin.audit.outbox.delivered";
    public static final String DELIVERY_FAILED_METRIC = "rider.admin.audit.outbox.delivery.failed";

    public static final int MAX_ERROR_LENGTH = 200;
}
