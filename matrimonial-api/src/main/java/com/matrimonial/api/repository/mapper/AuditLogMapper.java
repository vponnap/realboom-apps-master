package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.AuditLog;
import com.matrimonial.api.repository.document.AuditLogDocument;
import org.springframework.stereotype.Component;

@Component
public class AuditLogMapper {

    public AuditLogDocument toDocument(AuditLog auditLog) {
        if (auditLog == null) return null;
        return AuditLogDocument.builder()
                .id(auditLog.getId())
                .actorUserId(auditLog.getActorUserId())
                .action(auditLog.getAction())
                .entityType(auditLog.getEntityType())
                .entityId(auditLog.getEntityId())
                .details(auditLog.getDetails())
                .createdAt(auditLog.getCreatedAt())
                .build();
    }

    public AuditLog toDomain(AuditLogDocument document) {
        if (document == null) return null;
        return AuditLog.builder()
                .id(document.getId())
                .actorUserId(document.getActorUserId())
                .action(document.getAction())
                .entityType(document.getEntityType())
                .entityId(document.getEntityId())
                .details(document.getDetails())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
