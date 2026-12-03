package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogResponse {
    private String id;
    private String actorUserId;
    private String actorEmail;
    private DomainEnums.AuditAction action;
    private DomainEnums.AuditEntityType entityType;
    private String entityId;
    private String details;
    private Instant createdAt;
}
