package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ComplaintCategory;
import com.matrimonial.api.domain.ComplaintStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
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
@Table(name = "complaints")
public class ComplaintEntity {

    @Id
    private String id;
    private String tenantId;
    private String customerUserId;
    private String agentUserId;
    private String franchiseId;
    @Enumerated(EnumType.STRING)
    private ComplaintCategory category;
    private String message;
    @Enumerated(EnumType.STRING)
    private ComplaintStatus status;
    private Instant franchiseDueAt;
    private String resolution;
    private String resolvedByUserId;
    private Instant escalatedAt;
    private Instant resolvedAt;
    private Instant createdAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
