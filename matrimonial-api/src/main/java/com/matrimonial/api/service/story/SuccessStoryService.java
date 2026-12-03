package com.matrimonial.api.service.story;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.dto.SubmitSuccessStoryRequest;
import com.matrimonial.api.dto.SuccessStoryResponse;
import com.matrimonial.api.exception.InvalidSuccessStoryException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import com.matrimonial.api.service.ops.OpsNotificationService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Submission is open to either side of a matched couple - whoever submits names the other
 * as partner, with no separate partner co-sign/confirmation step. A real two-party consent
 * flow would be a meaningfully bigger feature; this is the MVP1-appropriate version.
 */
@Service
@RequiredArgsConstructor
public class SuccessStoryService {

    private final SuccessStoryRepository successStoryRepository;
    private final ProfileRepository profileRepository;
    private final ProfileService profileService;
    private final ProfileVisibilityService profileVisibilityService;
    private final OpsNotificationService opsNotificationService;

    public SuccessStoryResponse submitStory(String userId, SubmitSuccessStoryRequest request) {
        Profile submitter = profileService.findOwnProfileOrThrow(userId);
        String partnerProfileId = request.getPartnerProfileId();

        if (submitter.getId().equals(partnerProfileId)) {
            throw new InvalidSuccessStoryException("You cannot submit a success story about yourself", "INVALID_SUCCESS_STORY.selfSubmission");
        }
        if (com.matrimonial.api.util.ContactInfoDetector.containsContactInfo(request.getTitle()) || com.matrimonial.api.util.ContactInfoDetector.containsContactInfo(request.getStory())) {
            throw new com.matrimonial.api.exception.ContactInfoNotAllowedException();
        }
        Profile partner = profileRepository.findById(partnerProfileId).orElseThrow(ProfileNotFoundException::new);

        if (!profileVisibilityService.isMutualMatch(submitter.getId(), partnerProfileId)) {
            throw new InvalidSuccessStoryException("A success story can only be submitted about a mutual match", "INVALID_SUCCESS_STORY.notMutualMatch");
        }

        Instant now = Instant.now();
        SuccessStory story = SuccessStory.builder()
                .submitterProfileId(submitter.getId())
                .partnerProfileId(partnerProfileId)
                .title(request.getTitle())
                .story(request.getStory())
                .status(DomainEnums.ReviewStatus.PENDING_REVIEW)
                .createdAt(now)
                .updatedAt(now)
                .build();

        SuccessStory saved = successStoryRepository.save(story);

        opsNotificationService.notify(DomainEnums.OpsNotificationType.SUCCESS_STORY_PENDING,
                "\"" + saved.getTitle() + "\" is awaiting review", saved.getId());

        return toResponse(saved, submitter, partner);
    }

    /** A user's own submissions are small enough to fetch in full and slice in memory - not worth a dedicated paginated repository query. */
    public Page<SuccessStoryResponse> listMySubmittedStories(String userId, Pageable pageable) {
        return InMemoryPaginator.paginate(listAllMySubmittedStories(userId), pageable,
                java.util.Comparator.comparing(SuccessStoryResponse::getCreatedAt).reversed());
    }

    /** Unbounded - used internally by DataExportService, which needs the whole history in one snapshot, not a UI page. */
    public List<SuccessStoryResponse> listAllMySubmittedStories(String userId) {
        Profile submitter = profileService.findOwnProfileOrThrow(userId);
        return successStoryRepository.findBySubmitterProfileId(submitter.getId()).stream()
                .map(this::toResponseWithNames)
                .sorted(java.util.Comparator.comparing(SuccessStoryResponse::getCreatedAt).reversed())
                .toList();
    }

    public Page<SuccessStoryResponse> listApprovedStories(Pageable pageable) {
        // Public to every member: the reviewer and the review notes are internal, so they are left out.
        return successStoryRepository.findByStatus(DomainEnums.ReviewStatus.APPROVED, pageable).map(this::toResponseWithNames).map(response -> {
            response.setReviewerUserId(null);
            response.setReviewNotes(null);
            return response;
        });
    }

    private SuccessStoryResponse toResponseWithNames(SuccessStory story) {
        Profile submitter = profileRepository.findById(story.getSubmitterProfileId()).orElse(null);
        Profile partner = profileRepository.findById(story.getPartnerProfileId()).orElse(null);
        return toResponse(story, submitter, partner);
    }

    private SuccessStoryResponse toResponse(SuccessStory story, Profile submitter, Profile partner) {
        return SuccessStoryResponse.builder()
                .id(story.getId())
                .submitterProfileId(story.getSubmitterProfileId())
                .submitterFullName(submitter != null ? submitter.getFullName() : null)
                .partnerProfileId(story.getPartnerProfileId())
                .partnerFullName(partner != null ? partner.getFullName() : null)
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
