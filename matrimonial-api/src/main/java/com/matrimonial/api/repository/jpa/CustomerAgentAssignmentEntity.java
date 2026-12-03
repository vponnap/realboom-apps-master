package com.matrimonial.api.repository.jpa;

import jakarta.persistence.Entity;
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
@Table(name = "customer_agent_assignments")
public class CustomerAgentAssignmentEntity {

    @Id
    private String id;
    private String tenantId;
    private String customerUserId;
    private String agentUserId;
    private String franchiseId;
    private String previousAgentUserId;
    private Instant assignedAt;
    private String assignedBy;
    private String reason;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
