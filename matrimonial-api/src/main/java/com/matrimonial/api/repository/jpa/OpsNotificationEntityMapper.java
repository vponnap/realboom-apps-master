package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.OpsNotification;
import org.springframework.stereotype.Component;

@Component
class OpsNotificationEntityMapper {

    OpsNotificationEntity toEntity(OpsNotification notification) {
        if (notification == null) {
            return null;
        }
        return OpsNotificationEntity.builder()
                .id(notification.getId())
                .type(notification.getType())
                .message(notification.getMessage())
                .relatedEntityId(notification.getRelatedEntityId())
                .read(notification.isRead())
                .tenantId(notification.getTenantId())
                .createdAt(notification.getCreatedAt())
                .build();
    }

    OpsNotification toDomain(OpsNotificationEntity entity) {
        if (entity == null) {
            return null;
        }
        return OpsNotification.builder()
                .id(entity.getId())
                .type(entity.getType())
                .message(entity.getMessage())
                .relatedEntityId(entity.getRelatedEntityId())
                .read(entity.isRead())
                .tenantId(entity.getTenantId())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
