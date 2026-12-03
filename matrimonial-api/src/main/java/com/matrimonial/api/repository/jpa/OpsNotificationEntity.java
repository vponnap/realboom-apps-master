package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "ops_notifications")
public class OpsNotificationEntity {

    @Id
    private String id;

    @Enumerated(EnumType.STRING)
    @NotNull
    private DomainEnums.OpsNotificationType type;

    @Column(length = 1000, nullable = false)
    @NotBlank
    private String message;

    @Column(nullable = false)
    @NotBlank
    private String relatedEntityId;

    @Column(name = "`read`")
    private boolean read;

    /** See OpsNotification.tenantId. */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @NotNull
    private Instant createdAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
