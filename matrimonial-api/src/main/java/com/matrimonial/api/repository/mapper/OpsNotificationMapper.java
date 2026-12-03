package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.OpsNotification;
import com.matrimonial.api.repository.document.OpsNotificationDocument;
import org.springframework.stereotype.Component;

@Component
public class OpsNotificationMapper {

    public OpsNotificationDocument toDocument(OpsNotification notification) {
        if (notification == null) {
            return null;
        }
        return OpsNotificationDocument.builder()
                .id(notification.getId())
                .type(notification.getType())
                .message(notification.getMessage())
                .relatedEntityId(notification.getRelatedEntityId())
                .read(notification.isRead())
                .tenantId(notification.getTenantId())
                .createdAt(notification.getCreatedAt())
                .build();
    }

    public OpsNotification toDomain(OpsNotificationDocument document) {
        if (document == null) {
            return null;
        }
        return OpsNotification.builder()
                .id(document.getId())
                .type(document.getType())
                .message(document.getMessage())
                .relatedEntityId(document.getRelatedEntityId())
                .read(document.isRead())
                .tenantId(document.getTenantId())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
