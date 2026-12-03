package com.railcab.reports.domain.events;

import com.railcab.reports.notification.service.NotificationService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class ReportUserNotificationEventListener {

    private final NotificationService notificationService;

    public ReportUserNotificationEventListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @EventListener
    public void onUserNotificationEvent(ReportUserNotificationEvent event) {
        if (event == null) {
            return;
        }
        if (StringUtils.hasText(event.userId())) {
            notificationService.sendSystemNotification(event.userId(), event.title(), event.message(), event.module(),
                    event.type());
        } else {
            notificationService.sendNotification(event.title(), event.message(), event.module(), event.type());
        }
    }
}
