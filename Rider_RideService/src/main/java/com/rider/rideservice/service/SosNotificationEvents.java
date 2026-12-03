package com.rider.rideservice.service;

/** Fixed NMS values used by SOS notifications: event keys and the origin metadata sent with them. */
public final class SosNotificationEvents {

    /** Ops/on-call alert sent immediately when an SOS is raised. */
    public static final String ALERT_RAISED = "SOS_ALERT_RAISED";

    /** Ops/on-call alert sent when an unacknowledged SOS is escalated. */
    public static final String ALERT_ESCALATED = "SOS_ALERT_ESCALATED";

    /** SMS to the customer's emergency contact. */
    public static final String CONTACT_ALERT = "SOS_CONTACT_ALERT";

    /** NMS origin: the service asking for the notification. */
    public static final String NMS_SOURCE_SERVICE = RideNotificationConstants.NMS_SOURCE_SERVICE;

    /** NMS origin: entity type the SOS notifications are about (entity id is the alert id). */
    public static final String NMS_ENTITY_TYPE_SOS_ALERT = "SOS_ALERT";

    private SosNotificationEvents() {
    }
}
