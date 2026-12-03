package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;
import com.matrimonial.api.repository.document.FranchiseProposalEventDocument;
import org.springframework.stereotype.Component;

/** Maps {@link FranchiseProposalEvent} to and from its Mongo document. */
@Component
public class FranchiseProposalEventMapper {

    public FranchiseProposalEventDocument toDocument(FranchiseProposalEvent domain) {
        if (domain == null) {
            return null;
        }
        return FranchiseProposalEventDocument.builder()
                .id(domain.getId())
                .proposalId(domain.getProposalId())
                .tenantId(domain.getTenantId())
                .fromStage(domain.getFromStage())
                .toStage(domain.getToStage())
                .actorUserId(domain.getActorUserId())
                .answeredBy(domain.getAnsweredBy())
                .channel(domain.getChannel())
                .reason(domain.getReason())
                .note(domain.getNote())
                .at(domain.getAt())
                .build();
    }

    public FranchiseProposalEvent toDomain(FranchiseProposalEventDocument document) {
        if (document == null) {
            return null;
        }
        return FranchiseProposalEvent.builder()
                .id(document.getId())
                .proposalId(document.getProposalId())
                .tenantId(document.getTenantId())
                .fromStage(document.getFromStage())
                .toStage(document.getToStage())
                .actorUserId(document.getActorUserId())
                .answeredBy(document.getAnsweredBy())
                .channel(document.getChannel())
                .reason(document.getReason())
                .note(document.getNote())
                .at(document.getAt())
                .build();
    }
}
