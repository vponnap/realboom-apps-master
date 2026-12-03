package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.AuditLog;
import org.springframework.stereotype.Component;

@Component
class AuditLogEntityMapper {

    AuditLogEntity toEntity(AuditLog auditLog) {
        if (auditLog == null) return null;
        return AuditLogEntity.builder()
                .id(auditLog.getId())
                .actorUserId(auditLog.getActorUserId())
                .action(auditLog.getAction())
                .entityType(auditLog.getEntityType())
                .entityId(auditLog.getEntityId())
                .details(auditLog.getDetails())
                .createdAt(auditLog.getCreatedAt())
                .build();
    }

    AuditLog toDomain(AuditLogEntity entity) {
        if (entity == null) return null;
        return AuditLog.builder()
                .id(entity.getId())
                .actorUserId(entity.getActorUserId())
                .action(entity.getAction())
                .entityType(entity.getEntityType())
                .entityId(entity.getEntityId())
                .details(entity.getDetails())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
