package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.AgentRating;
import com.matrimonial.api.repository.document.AgentRatingDocument;
import org.springframework.stereotype.Component;

@Component
public class AgentRatingMapper {

    public AgentRatingDocument toDocument(AgentRating d) {
        if (d == null) return null;
        return AgentRatingDocument.builder()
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

    public AgentRating toDomain(AgentRatingDocument d) {
        if (d == null) return null;
        return AgentRating.builder()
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
}
