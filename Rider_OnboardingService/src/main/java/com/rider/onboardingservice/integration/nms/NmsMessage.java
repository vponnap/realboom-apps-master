package com.rider.onboardingservice.integration.nms;

import java.util.List;
import java.util.Map;

/**
 * One notification to one person, in the shape of Rider_NMS's NotificationRequest (POST /api/v1/nms/notify).
 * {@code toEmail} reaches EMAIL; {@code toPhone} (E.164) reaches SMS and WHATSAPP; {@code userIds} reach IN_APP and
 * FCM_PUSH. {@code channels} limits which of those are attempted.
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
