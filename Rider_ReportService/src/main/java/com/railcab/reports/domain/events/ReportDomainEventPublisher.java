package com.railcab.reports.domain.events;

import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
public class ReportDomainEventPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public ReportDomainEventPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    public void publishJobLifecycle(ReportJobLifecycleEventType eventType, ReportsMetadata metadata, String userId,
                                    String failureReason) {
        eventPublisher.publishEvent(new ReportJobLifecycleEvent(eventType, metadata, userId, failureReason));
    }

    public void publishUserNotification(String userId, String title, String message, String module, String type) {
        eventPublisher.publishEvent(new ReportUserNotificationEvent(userId, title, message, module, type));
    }
}
