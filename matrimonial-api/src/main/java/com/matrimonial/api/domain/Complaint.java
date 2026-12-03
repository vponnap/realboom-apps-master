package com.matrimonial.api.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A customer's complaint about the agent who manages them (or, when they have none, about the service). It starts with the customer's
 * franchise; if the franchise does not resolve it by {@code franchiseDueAt} or passes it on, it goes to HQ.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Complaint {
    private String id;
    private String tenantId;
    private String customerUserId;
    /** The agent complained about; null when the customer has no agent. */
    private String agentUserId;
    /** The customer's franchise; null when the organization served the customer itself (then only HQ sees it). */
    private String franchiseId;
    private ComplaintCategory category;
    private String message;
    private ComplaintStatus status;
    /** When the franchise must have acted before the complaint goes to HQ by itself. */
    private Instant franchiseDueAt;
    private String resolution;
    private String resolvedByUserId;
    private Instant escalatedAt;
    private Instant resolvedAt;
    private Instant createdAt;
}
