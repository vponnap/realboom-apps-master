package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.dto.SuccessStoryResponse;
import com.matrimonial.api.exception.InvalidReviewDecisionException;
import com.matrimonial.api.exception.SuccessStoryNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class SuccessStoryReviewService {

    private final SuccessStoryRepository successStoryRepository;
    private final ProfileRepository profileRepository;
    private final AuditLogService auditLogService;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public Page<SuccessStoryResponse> reviewQueue(DomainEnums.ReviewStatus status, Pageable pageable) {
        DomainEnums.ReviewStatus effectiveStatus = status != null ? status : DomainEnums.ReviewStatus.PENDING_REVIEW;
        return organizationVisibility.keepVisible(successStoryRepository.findByStatus(effectiveStatus, pageable), pageable,
                story -> organizationVisibility.callerCanSeeProfileId(story.getSubmitterProfileId())).map(this::toResponse);
    }

    public SuccessStoryResponse approve(String reviewerUserId, String storyId, ReviewDecisionRequest request) {
        return decide(reviewerUserId, storyId, DomainEnums.ReviewStatus.APPROVED, request.getNotes());
    }

    public SuccessStoryResponse reject(String reviewerUserId, String storyId, ReviewDecisionRequest request) {
        if (request.getNotes() == null || request.getNotes().isBlank()) {
            throw new InvalidReviewDecisionException("A reason is required to reject a success story");
        }
        return decide(reviewerUserId, storyId, DomainEnums.ReviewStatus.REJECTED, request.getNotes());
    }

    private SuccessStoryResponse decide(String reviewerUserId, String storyId, DomainEnums.ReviewStatus decision, String notes) {
        SuccessStory story = findStoryOrThrow(storyId);
        Instant now = Instant.now();

        story.setStatus(decision);
        story.setReviewerUserId(reviewerUserId);
        story.setReviewedAt(now);
        story.setReviewNotes(notes);
        story.setUpdatedAt(now);

        SuccessStory saved = successStoryRepository.save(story);
        if (decision == DomainEnums.ReviewStatus.APPROVED && saved.getProposalId() != null) {
            markMarried(saved);
        }

        auditLogService.record(reviewerUserId,
                decision == DomainEnums.ReviewStatus.APPROVED ? DomainEnums.AuditAction.SUCCESS_STORY_APPROVED : DomainEnums.AuditAction.SUCCESS_STORY_REJECTED,
                DomainEnums.AuditEntityType.SUCCESS_STORY, storyId, notes);

        return toResponse(saved);
    }

    /** A story from a confirmed marriage ends both searches: the two profiles stop being shown (kept for the record). */
    private void markMarried(SuccessStory story) {
        for (String profileId : new String[] {story.getSubmitterProfileId(), story.getPartnerProfileId()}) {
            profileRepository.findById(profileId).ifPresent(profile -> {
                profile.setReviewStatus(DomainEnums.ReviewStatus.MARRIED);
                profile.setUpdatedAt(Instant.now());
                profileRepository.save(profile);
            });
        }
    }

    private SuccessStory findStoryOrThrow(String storyId) {
        return successStoryRepository.findById(storyId)
                .filter(story -> organizationVisibility.callerCanSeeProfileId(story.getSubmitterProfileId()))
                .orElseThrow(SuccessStoryNotFoundException::new);
    }

    private SuccessStoryResponse toResponse(SuccessStory story) {
        String submitterFullName = profileRepository.findById(story.getSubmitterProfileId())
                .map(com.matrimonial.api.domain.Profile::getFullName).orElse(null);
        String partnerFullName = profileRepository.findById(story.getPartnerProfileId())
                .map(com.matrimonial.api.domain.Profile::getFullName).orElse(null);

        return SuccessStoryResponse.builder()
                .id(story.getId())
                .submitterProfileId(story.getSubmitterProfileId())
                .submitterFullName(submitterFullName)
                .partnerProfileId(story.getPartnerProfileId())
                .partnerFullName(partnerFullName)
                .title(story.getTitle())
                .story(story.getStory())
                .status(story.getStatus())
                .createdAt(story.getCreatedAt())
                .reviewerUserId(story.getReviewerUserId())
                .reviewedAt(story.getReviewedAt())
                .reviewNotes(story.getReviewNotes())
                .build();
    }
}
