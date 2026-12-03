package com.matrimonial.api.service.notification;

import com.matrimonial.api.domain.DomainEnums;

import java.util.Map;

/** Tells one member or staff user about something. Delivery, channels and device tokens belong to Rider_NMS. */
public interface NotificationService {

    /**
     * @param data accepted for source compatibility; NMS carries no per-message push data, so it is not delivered
     */
    void sendPush(String userId, DomainEnums.NotificationType type, String title, String body, Map<String, String> data);
}
