package com.matrimonial.api.repository;

import com.matrimonial.api.domain.AgentRating;

import java.util.List;
import java.util.Optional;

/** Port for customers' ratings of their agents. */
public interface AgentRatingRepository {
    AgentRating save(AgentRating rating);

    Optional<AgentRating> findById(String id);

    /** The rating this customer already gave this agent for this proposal (null proposal = the general rating). */
    Optional<AgentRating> findExisting(String customerUserId, String agentUserId, String proposalId);

    /** The newest ratings of an agent, newest first. */
    List<AgentRating> findByAgentUserId(String agentUserId, int limit);
}
