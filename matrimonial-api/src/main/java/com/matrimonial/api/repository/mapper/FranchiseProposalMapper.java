package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.repository.document.FranchiseProposalDocument;
import org.springframework.stereotype.Component;

/** Maps {@link FranchiseProposal} to and from its Mongo document. */
@Component
public class FranchiseProposalMapper {

    public FranchiseProposalDocument toDocument(FranchiseProposal domain) {
        if (domain == null) {
            return null;
        }
        return FranchiseProposalDocument.builder()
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

    public FranchiseProposal toDomain(FranchiseProposalDocument document) {
        if (document == null) {
            return null;
        }
        return FranchiseProposal.builder()
                .id(document.getId())
                .tenantId(document.getTenantId())
                .franchiseId(document.getFranchiseId())
                .franchiseBId(document.getFranchiseBId())
                .profileAId(document.getProfileAId())
                .profileBId(document.getProfileBId())
                .stage(document.getStage())
                .meetingAt(document.getMeetingAt())
                .meetingVenue(document.getMeetingVenue())
                .weddingDate(document.getWeddingDate())
                .declineReason(document.getDeclineReason())
                .confirmedAAt(document.getConfirmedAAt())
                .confirmedAMode(document.getConfirmedAMode())
                .confirmedAEvidence(document.getConfirmedAEvidence())
                .confirmedBAt(document.getConfirmedBAt())
                .confirmedBMode(document.getConfirmedBMode())
                .confirmedBEvidence(document.getConfirmedBEvidence())
                .commissionStatus(document.getCommissionStatus())
                .commissionError(document.getCommissionError())
                .commissionPostedAt(document.getCommissionPostedAt())
                .meetingReminderSentAt(document.getMeetingReminderSentAt())
                .firstResponseDueAt(document.getFirstResponseDueAt())
                .slaBreachNotifiedAt(document.getSlaBreachNotifiedAt())
                .createdBy(document.getCreatedBy())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .version(document.getVersion())
                .build();
    }
}
