package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;
import org.springframework.stereotype.Component;

/** Maps {@link FranchiseProposalEvent} to and from its JPA entity. */
@Component
class FranchiseProposalEventEntityMapper {

    FranchiseProposalEventEntity toEntity(FranchiseProposalEvent domain) {
        if (domain == null) {
            return null;
        }
        return FranchiseProposalEventEntity.builder()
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

    FranchiseProposalEvent toDomain(FranchiseProposalEventEntity entity) {
        if (entity == null) {
            return null;
        }
        return FranchiseProposalEvent.builder()
                .id(entity.getId())
                .proposalId(entity.getProposalId())
                .tenantId(entity.getTenantId())
                .fromStage(entity.getFromStage())
                .toStage(entity.getToStage())
                .actorUserId(entity.getActorUserId())
                .answeredBy(entity.getAnsweredBy())
                .channel(entity.getChannel())
                .reason(entity.getReason())
                .note(entity.getNote())
                .at(entity.getAt())
                .build();
    }
}
