package com.matrimonial.api.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Who manages a customer today. One current row per customer: the agent whose phone and e-mail other customers are shown, whose
 * customer the person is for scoping, and who is told when the customer asks to be introduced. A null {@code agentUserId} means the
 * customer waits in the franchise's pool (their agent left and nobody has taken over yet).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerAgentAssignment {
    private String id;
    private String tenantId;
    private String customerUserId;
    /** The managing agent's user id; null while the customer is in the franchise pool. */
    private String agentUserId;
    private String franchiseId;
    /** The agent before the latest change; null for the first assignment. */
    private String previousAgentUserId;
    private Instant assignedAt;
    /** The user who made the latest change, or a system marker such as MIGRATION. */
    private String assignedBy;
    private String reason;
}
