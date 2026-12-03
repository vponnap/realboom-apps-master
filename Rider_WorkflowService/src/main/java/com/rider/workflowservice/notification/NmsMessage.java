package com.rider.workflowservice.notification;

import java.util.List;
import java.util.Map;

/**
 * One notification to one person, in the shape of Rider_NMS's NotificationRequest (POST /api/v1/nms/notify).
 * {@code userIds} reach IN_APP and FCM_PUSH (device tokens are looked up by user id); {@code toEmail} reaches EMAIL;
 * {@code toPhone} (10-digit) reaches SMS and WHATSAPP. {@code channels} limits which of those are attempted.
 */
public record NmsMessage(
        String event,
        Map<String, String> variables,
        List<String> userIds,
        List<String> toEmail,
        String toPhone,
        List<String> channels
) {
}
