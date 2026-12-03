package com.matrimonial.api.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A customer's rating (1 to 5) of the agent who manages them, optionally for one closed proposal. One rating per customer, agent and proposal. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentRating {
    private String id;
    private String tenantId;
    private String customerUserId;
    private String agentUserId;
    /** The closed proposal the rating is about; null for a general rating of the agent. */
    private String proposalId;
    private int score;
    private String comment;
    private Instant createdAt;
}
