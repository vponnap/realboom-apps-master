package com.matrimonial.api.service.story;

import com.matrimonial.api.domain.ConsentPurpose;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.dto.franchise.ProposalSuccessStoryRequest;
import com.matrimonial.api.exception.ContactInfoNotAllowedException;
import com.matrimonial.api.exception.CustomerConsentRequiredException;
import com.matrimonial.api.exception.InvalidProposalException;
import com.matrimonial.api.exception.InvalidSuccessStoryException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.exception.ProposalNotFoundException;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import com.matrimonial.api.service.agent.CustomerConsentService;
import com.matrimonial.api.service.franchise.FranchiseCustomerAccess;
import com.matrimonial.api.util.ContactInfoDetector;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/**
 * An agent turns a confirmed marriage into a success story: the proposal must be CONFIRMED by both families, both customers must
 * have consented to a success story, and the proof (wedding photo or invitation) must be attached. The story then waits for HQ's
 * approval like any other; when it is approved both profiles are marked married and hidden (see SuccessStoryReviewService).
 * One story per proposal. The caller only reaches proposals of their own franchises.
 */
@Service
@RequiredArgsConstructor
public class ProposalSuccessStoryService {

    private final FranchiseProposalRepository proposals;
    private final ProfileRepository profiles;
    private final SuccessStoryRepository stories;
    private final FranchiseCustomerAccess access;
    private final CustomerConsentService consents;
    private final Clock clock;

    public SuccessStory submit(String tenantId, String proposalId, ProposalSuccessStoryRequest request) {
        FranchiseProposal proposal = proposals.findByIdAndTenantId(proposalId, tenantId).orElseThrow(ProposalNotFoundException::new);
        if (!access.allowsAnyFranchise(proposal.getFranchiseId(), proposal.getFranchiseBId())) {
            throw new ProposalNotFoundException();
        }
        if (proposal.getStage() != ProposalStage.CONFIRMED) {
            throw new InvalidProposalException("Only a proposal whose marriage both families confirmed can become a success story");
        }
        if (ContactInfoDetector.containsContactInfo(request.title()) || ContactInfoDetector.containsContactInfo(request.story())) {
            throw new ContactInfoNotAllowedException();
        }
        Profile a = profiles.findById(proposal.getProfileAId()).orElseThrow(ProfileNotFoundException::new);
        Profile b = profiles.findById(proposal.getProfileBId()).orElseThrow(ProfileNotFoundException::new);
        if (!consents.hasActive(a.getUserId(), ConsentPurpose.SUCCESS_STORY) || !consents.hasActive(b.getUserId(), ConsentPurpose.SUCCESS_STORY)) {
            throw new CustomerConsentRequiredException();
        }
        if (stories.findByProposalId(proposalId).isPresent()) {
            throw new InvalidSuccessStoryException("A success story already exists for this marriage", "INVALID_SUCCESS_STORY.alreadyExists");
        }
        Instant now = clock.instant();
        return stories.save(SuccessStory.builder()
                .submitterProfileId(a.getId())
                .partnerProfileId(b.getId())
                .title(request.title().trim())
                .story(request.story().trim())
                .proposalId(proposalId)
                .proofDocumentId(request.proofDocumentId().trim())
                .status(DomainEnums.ReviewStatus.PENDING_REVIEW)
                .createdAt(now)
                .updatedAt(now)
                .build());
    }
}
