package com.railcab.reports.domain.events;

public record ReportUserNotificationEvent(
        String userId,
        String title,
        String message,
        String module,
        String type
) {
}
