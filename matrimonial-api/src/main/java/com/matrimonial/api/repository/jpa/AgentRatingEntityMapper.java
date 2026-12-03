package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.AgentRating;
import org.springframework.stereotype.Component;

@Component
class AgentRatingEntityMapper {

    AgentRatingEntity toEntity(AgentRating d) {
        if (d == null) return null;
        return AgentRatingEntity.builder()
                .id(d.getId())
                .tenantId(d.getTenantId())
                .customerUserId(d.getCustomerUserId())
                .agentUserId(d.getAgentUserId())
                .proposalId(d.getProposalId())
                .score(d.getScore())
                .comment(d.getComment())
                .createdAt(d.getCreatedAt())
                .build();
    }

    AgentRating toDomain(AgentRatingEntity e) {
        if (e == null) return null;
        return AgentRating.builder()
                .id(e.getId())
                .tenantId(e.getTenantId())
                .customerUserId(e.getCustomerUserId())
                .agentUserId(e.getAgentUserId())
                .proposalId(e.getProposalId())
                .score(e.getScore())
                .comment(e.getComment())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
