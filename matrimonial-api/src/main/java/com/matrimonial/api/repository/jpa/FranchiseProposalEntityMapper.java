package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseProposal;
import org.springframework.stereotype.Component;

/** Maps {@link FranchiseProposal} to and from its JPA entity. */
@Component
class FranchiseProposalEntityMapper {

    FranchiseProposalEntity toEntity(FranchiseProposal domain) {
        if (domain == null) {
            return null;
        }
        return FranchiseProposalEntity.builder()
                .id(domain.getId())
                .tenantId(domain.getTenantId())
                .franchiseId(domain.getFranchiseId())
                .franchiseBId(domain.getFranchiseBId())
                .profileAId(domain.getProfileAId())
                .profileBId(domain.getProfileBId())
                .stage(domain.getStage())
                .meetingAt(domain.getMeetingAt())
                .meetingVenue(domain.getMeetingVenue())
                .weddingDate(domain.getWeddingDate())
                .declineReason(domain.getDeclineReason())
                .confirmedAAt(domain.getConfirmedAAt())
                .confirmedAMode(domain.getConfirmedAMode())
                .confirmedAEvidence(domain.getConfirmedAEvidence())
                .confirmedBAt(domain.getConfirmedBAt())
                .confirmedBMode(domain.getConfirmedBMode())
                .confirmedBEvidence(domain.getConfirmedBEvidence())
                .commissionStatus(domain.getCommissionStatus())
                .commissionError(domain.getCommissionError())
                .commissionPostedAt(domain.getCommissionPostedAt())
                .meetingReminderSentAt(domain.getMeetingReminderSentAt())
                .firstResponseDueAt(domain.getFirstResponseDueAt())
                .slaBreachNotifiedAt(domain.getSlaBreachNotifiedAt())
                .createdBy(domain.getCreatedBy())
                .createdAt(domain.getCreatedAt())
                .updatedAt(domain.getUpdatedAt())
                .version(domain.getVersion())
                .build();
    }

    FranchiseProposal toDomain(FranchiseProposalEntity entity) {
        if (entity == null) {
            return null;
        }
        return FranchiseProposal.builder()
                .id(entity.getId())
                .tenantId(entity.getTenantId())
                .franchiseId(entity.getFranchiseId())
                .franchiseBId(entity.getFranchiseBId())
                .profileAId(entity.getProfileAId())
                .profileBId(entity.getProfileBId())
                .stage(entity.getStage())
                .meetingAt(entity.getMeetingAt())
                .meetingVenue(entity.getMeetingVenue())
                .weddingDate(entity.getWeddingDate())
                .declineReason(entity.getDeclineReason())
                .confirmedAAt(entity.getConfirmedAAt())
                .confirmedAMode(entity.getConfirmedAMode())
                .confirmedAEvidence(entity.getConfirmedAEvidence())
                .confirmedBAt(entity.getConfirmedBAt())
                .confirmedBMode(entity.getConfirmedBMode())
                .confirmedBEvidence(entity.getConfirmedBEvidence())
                .commissionStatus(entity.getCommissionStatus())
                .commissionError(entity.getCommissionError())
                .commissionPostedAt(entity.getCommissionPostedAt())
                .meetingReminderSentAt(entity.getMeetingReminderSentAt())
                .firstResponseDueAt(entity.getFirstResponseDueAt())
                .slaBreachNotifiedAt(entity.getSlaBreachNotifiedAt())
                .createdBy(entity.getCreatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .version(entity.getVersion())
                .build();
    }
}
