package com.matrimonial.api.repository.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "customer_agent_assignments")
@CompoundIndex(name = "ix_caa_tenant_agent", def = "{'tenantId': 1, 'agentUserId': 1}")
public class CustomerAgentAssignmentDocument {
    @Id
    private String id;
    private String tenantId;
    @Indexed(unique = true)
    private String customerUserId;
    private String agentUserId;
    private String franchiseId;
    private String previousAgentUserId;
    private Instant assignedAt;
    private String assignedBy;
    private String reason;
}
