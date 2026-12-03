package com.matrimonial.api.dto.franchise;

import java.time.Instant;

/** Who manages a customer after a change. */
public record CustomerAgentAssignmentResponse(String customerUserId, String agentUserId, String franchiseId,
                                              String previousAgentUserId, Instant assignedAt, String reason) {
}
