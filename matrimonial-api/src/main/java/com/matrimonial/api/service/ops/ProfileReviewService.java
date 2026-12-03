package com.matrimonial.api.service.ops;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileReview;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.exception.InvalidReviewDecisionException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ProfileReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProfileReviewService {

    private final ProfileRepository profileRepository;
    private final ProfileReviewRepository profileReviewRepository;
    private final AuditLogService auditLogService;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public Page<ProfileResponse> reviewQueue(DomainEnums.ReviewStatus status, Pageable pageable) {
        DomainEnums.ReviewStatus effectiveStatus = status != null ? status : DomainEnums.ReviewStatus.PENDING_REVIEW;

        ProfileSearchCriteria criteria = ProfileSearchCriteria.builder()
                .reviewStatus(effectiveStatus)
                .build();

        return ownOrganization(profileRepository.search(criteria, pageable), pageable);
    }

    /** The page without the profiles of other organizations (the total is reduced by what was left out). */
    private Page<ProfileResponse> ownOrganization(Page<Profile> found, Pageable pageable) {
        List<ProfileResponse> visible = found.getContent().stream().filter(organizationVisibility::callerCanSee).map(this::toResponse).toList();
        long hidden = found.getNumberOfElements() - visible.size();
        return new org.springframework.data.domain.PageImpl<>(visible, pageable, Math.max(0, found.getTotalElements() - hidden));
    }

    public ProfileResponse getProfile(String profileId) {
        return toResponse(findProfileOrThrow(profileId));
    }

    /**
     * Lightweight lookup for RM Cases' "assign to me" search box - deliberately searches
     * across every reviewStatus (an RM needs to find an already-approved, actively-managed
     * member just as often as a pending one), unlike reviewQueue() above.
     */
    public Page<ProfileResponse> searchByName(String name, Pageable pageable) {
        ProfileSearchCriteria criteria = ProfileSearchCriteria.builder()
                .fullNameContains(name)
                .build();

        return ownOrganization(profileRepository.search(criteria, pageable), pageable);
    }

    public ProfileResponse approve(String reviewerUserId, String profileId, ReviewDecisionRequest request) {
        return decide(reviewerUserId, profileId, DomainEnums.ReviewStatus.APPROVED, request.getNotes());
    }

    public ProfileResponse reject(String reviewerUserId, String profileId, ReviewDecisionRequest request) {
        if (request.getNotes() == null || request.getNotes().isBlank()) {
            throw new InvalidReviewDecisionException("A reason is required to reject a profile");
        }
        return decide(reviewerUserId, profileId, DomainEnums.ReviewStatus.REJECTED, request.getNotes());
    }

    private ProfileResponse decide(String reviewerUserId, String profileId, DomainEnums.ReviewStatus decision, String notes) {
        Profile profile = findProfileOrThrow(profileId);
        Instant now = Instant.now();

        profile.setReviewStatus(decision);
        profile.setUpdatedAt(now);
        Profile saved = profileRepository.save(profile);

        profileReviewRepository.save(ProfileReview.builder()
                .profileId(profileId)
                .status(decision)
                .reviewerUserId(reviewerUserId)
                .reviewedAt(now)
                .notes(notes)
                .createdAt(now)
                .build());

        auditLogService.record(reviewerUserId,
                decision == DomainEnums.ReviewStatus.APPROVED ? DomainEnums.AuditAction.PROFILE_APPROVED : DomainEnums.AuditAction.PROFILE_REJECTED,
                DomainEnums.AuditEntityType.PROFILE, profileId, notes);

        return toResponse(saved);
    }

    private Profile findProfileOrThrow(String profileId) {
        // A profile of another organization looks like one that does not exist (trusted service callers are not limited).
        return profileRepository.findById(profileId).filter(organizationVisibility::callerCanSee).orElseThrow(ProfileNotFoundException::new);
    }

    private ProfileResponse toResponse(Profile profile) {
        return ProfileResponse.builder()
                .id(profile.getId())
                .fullName(profile.getFullName())
                .gender(profile.getGender())
                .dateOfBirth(profile.getDateOfBirth())
                .maritalStatus(profile.getMaritalStatus())
                .heightCm(profile.getHeightCm())
                .community(profile.getCommunity())
                .religion(profile.getReligion())
                .motherTongue(profile.getMotherTongue())
                .education(profile.getEducation())
                .profession(profile.getProfession())
                .annualIncome(Money.ofNullable(profile.getAnnualIncome(), profile.getAnnualIncomeCurrency()))
                .country(profile.getCountry())
                .state(profile.getState())
                .city(profile.getCity())
                .aboutMe(profile.getAboutMe())
                .photoIds(profile.getPhotoIds())
                .reviewStatus(profile.getReviewStatus())
                .build();
    }
}
