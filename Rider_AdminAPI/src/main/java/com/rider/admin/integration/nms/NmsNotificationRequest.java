package com.rider.admin.integration.nms;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * The fields of Rider_NMS's {@code NotificationRequest} this service sends to {@code POST /api/v1/nms/notify}: the event,
 * its template variables, the recipients and the origin (source service, event code, triggering user, entity,
 * correlation id, organization) that lets the message be traced from origin to delivery.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NmsNotificationRequest(
        String messageId,
        String correlationId,
        String sourceService,
        String eventCode,
        String triggeringUserId,
        String entityType,
        String entityId,
        String tenantId,
        String event,
        Map<String, String> variables,
        List<String> userIds) {
}
