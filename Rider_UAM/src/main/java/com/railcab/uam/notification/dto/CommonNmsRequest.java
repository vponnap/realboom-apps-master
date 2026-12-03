package com.railcab.uam.notification.dto;

public record CommonNmsRequest(
        String messageID,
        NmsNotificationRequest requestObject) {
}
