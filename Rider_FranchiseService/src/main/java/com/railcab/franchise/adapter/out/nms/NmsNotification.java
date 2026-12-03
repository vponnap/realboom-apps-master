package com.railcab.franchise.adapter.out.nms;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The body NMS accepts at {@code /api/v1/nms/notify}: the message id (NMS's idempotency key) around the request. The origin
 * fields (source service, event code, organization, triggering user, entity, correlation id) let NMS trace the message
 * from origin to destination.
 */
record NmsNotification(String messageID, Request requestObject) {

    /** The notification itself. {@code userIds}: the people an IN_APP or FCM_PUSH message goes to (NMS finds their devices). */
    record Request(String event, Map<String, String> variables, List<String> toEmail, String toPhone, List<String> fcmTokens,
                   List<String> channels, String sourceService, String eventCode, String tenantId, String triggeringUserId,
                   String entityType, String entityId, String correlationId,
                   @JsonInclude(JsonInclude.Include.NON_NULL) List<String> userIds) {

        /** A message addressed by email, phone or device token (no user ids). */
        Request(String event, Map<String, String> variables, List<String> toEmail, String toPhone, List<String> fcmTokens,
                List<String> channels, String sourceService, String eventCode, String tenantId, String triggeringUserId,
                String entityType, String entityId, String correlationId) {
            this(event, variables, toEmail, toPhone, fcmTokens, channels, sourceService, eventCode, tenantId, triggeringUserId, entityType,
                    entityId, correlationId, null);
        }
    }
}
