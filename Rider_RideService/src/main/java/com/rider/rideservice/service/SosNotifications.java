package com.rider.rideservice.service;

import com.rider.rideservice.client.dto.EmergencyContact;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.entity.SosAlertEntity;

import java.util.List;
import java.util.Map;

/**
 * Builds the NMS notifications for an SOS alert: {@link SosNotificationEvents#ALERT_RAISED} for the
 * immediate ops alert, {@link SosNotificationEvents#ALERT_ESCALATED} for the escalation and
 * {@link SosNotificationEvents#CONTACT_ALERT} for the emergency contact. Every request carries the NMS
 * origin (source service, event code, entity {@code SOS_ALERT}/alert id) for end-to-end tracing.
 */
final class SosNotifications {

    private SosNotifications() {
    }

    /** Immediate notification to the configured ops/on-call users (addressed by user id). */
    static NotificationRequest forOps(SosAlertEntity alert, List<String> opsUserIds) {
        return opsRequest(SosNotificationEvents.ALERT_RAISED, alert, opsUserIds);
    }

    /** Escalation notification to the configured ops/on-call users (addressed by user id). */
    static NotificationRequest forEscalation(SosAlertEntity alert, List<String> opsUserIds) {
        return opsRequest(SosNotificationEvents.ALERT_ESCALATED, alert, opsUserIds);
    }

    private static NotificationRequest opsRequest(String event, SosAlertEntity alert, List<String> opsUserIds) {
        return origin(NotificationRequest.builder(), event, alert)
                .variables(Map.of(
                        "alertId", alert.getId(),
                        "rideId", String.valueOf(alert.getRideId()),
                        "userId", String.valueOf(alert.getUserId()),
                        "lat", String.valueOf(alert.getLat()),
                        "lng", String.valueOf(alert.getLng())))
                .userIds(opsUserIds)
                .triggeringUserId(alert.getUserId())
                .build();
    }

    /** Notification to the customer's emergency contact (addressed by phone number). */
    static NotificationRequest forContact(SosAlertEntity alert, EmergencyContact contact) {
        return origin(NotificationRequest.builder(), SosNotificationEvents.CONTACT_ALERT, alert)
                .variables(Map.of(
                        "alertId", alert.getId(),
                        "rideId", String.valueOf(alert.getRideId()),
                        "contactName", String.valueOf(contact.name()),
                        "lat", String.valueOf(alert.getLat()),
                        "lng", String.valueOf(alert.getLng())))
                .toPhone(contact.phone())
                .build();
    }

    private static NotificationRequest.NotificationRequestBuilder origin(
            NotificationRequest.NotificationRequestBuilder builder, String event, SosAlertEntity alert) {
        return builder.event(event)
                .sourceService(SosNotificationEvents.NMS_SOURCE_SERVICE)
                .eventCode(event)
                .entityType(SosNotificationEvents.NMS_ENTITY_TYPE_SOS_ALERT)
                .entityId(alert.getId());
    }
}
