package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "audit_logs")
public class AuditLogDocument {
    @Id
    private String id;

    @NotBlank
    private String actorUserId;

    @NotNull
    private DomainEnums.AuditAction action;

    @NotNull
    private DomainEnums.AuditEntityType entityType;

    @NotBlank
    private String entityId;

    private String details;

    @NotNull
    private Instant createdAt;
}
