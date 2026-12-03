package com.matrimonial.api.service.franchise;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;
import com.matrimonial.api.dto.franchise.FranchiseAgentContact;
import com.matrimonial.api.dto.franchise.FranchiseBiodataResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalEventResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalSide;
import org.springframework.stereotype.Component;

/** Domain to response mapping for the franchise matrimony flow. */
@Component
public class FranchiseMatrimonyMapper {

    public FranchiseBiodataResponse toResponse(String profileId, String franchiseId, FranchiseBiodata biodata) {
        if (biodata == null) {
            return new FranchiseBiodataResponse(profileId, franchiseId, null, null, null, null, null, null, null, null, null, null, null,
                    null, null, null, null, null, null, false, null, null, null, null);
        }
        return new FranchiseBiodataResponse(profileId, franchiseId, biodata.getLandAcres(), biodata.getLandDetails(), biodata.getPropertyDetails(),
                biodata.getEmployer(), biodata.getJobSector(), biodata.getJobLocation(), biodata.getFatherName(), biodata.getFatherOccupation(),
                biodata.getMotherName(), biodata.getMotherOccupation(), biodata.getSiblings(), biodata.getNativePlace(), biodata.getRelatives(),
                biodata.getExpectations(), biodata.getBirthTime(), biodata.getBirthPlace(), biodata.getHoroscopeDocumentId(), biodata.hasConsent(),
                biodata.getConsentAt(), biodata.getConsentMode(), biodata.getConsentEvidenceDocumentId(), biodata.getUpdatedAt());
    }

    public FranchiseProposalResponse toResponse(FranchiseProposal proposal, Profile sideA, Profile sideB) {
        return toResponse(proposal, sideA, sideB, null, null);
    }

    /** As above, also naming each customer's own agent (the person to call), where known. */
    public FranchiseProposalResponse toResponse(FranchiseProposal proposal, Profile sideA, Profile sideB, FranchiseAgentContact agentA,
                                                FranchiseAgentContact agentB) {
        return new FranchiseProposalResponse(proposal.getId(), proposal.getFranchiseId(), proposal.getFranchiseBId(), side(proposal.getProfileAId(), sideA, agentA),
                side(proposal.getProfileBId(), sideB, agentB), proposal.getStage(), proposal.getMeetingAt(), proposal.getMeetingVenue(),
                proposal.getWeddingDate(), proposal.getDeclineReason(), proposal.getConfirmedAAt(), proposal.getConfirmedBAt(),
                proposal.getCommissionStatus(), proposal.getCommissionError(), proposal.getCreatedAt(), proposal.getUpdatedAt());
    }

    public FranchiseProposalEventResponse toResponse(FranchiseProposalEvent event) {
        return new FranchiseProposalEventResponse(event.getFromStage(), event.getToStage(), event.getActorUserId(), event.getAnsweredBy(),
                event.getChannel(), event.getReason(), event.getNote(), event.getAt());
    }

    private static FranchiseProposalSide side(String profileId, Profile profile, FranchiseAgentContact agent) {
        return new FranchiseProposalSide(profileId, profile != null ? profile.getFullName() : null, profile != null ? profile.getCity() : null, agent);
    }
}
