package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataAgentRatingJpaRepository extends JpaRepository<AgentRatingEntity, String> {
    java.util.Optional<AgentRatingEntity> findByCustomerUserIdAndAgentUserIdAndProposalId(String customerUserId, String agentUserId, String proposalId);

    java.util.Optional<AgentRatingEntity> findByCustomerUserIdAndAgentUserIdAndProposalIdIsNull(String customerUserId, String agentUserId);

    List<AgentRatingEntity> findByAgentUserId(String agentUserId, org.springframework.data.domain.Pageable pageable);

}
