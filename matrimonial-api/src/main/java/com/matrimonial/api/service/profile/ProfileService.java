package com.matrimonial.api.service.profile;



import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.PrivacySetting;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.dto.OtherProfileResponse;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.dto.UpdateProfileRequest;
import com.matrimonial.api.exception.InvalidProfileDataException;
import com.matrimonial.api.exception.ProfileAlreadyExistsException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.PreferenceRepository;
import com.matrimonial.api.repository.PrivacySettingRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.ops.OpsNotificationService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.util.AgeCalculator;
import com.matrimonial.api.util.ProfileCompletionCalculator;
import com.matrimonial.api.util.ProfileVerificationCalculator;
import com.matrimonial.api.service.workflow.ProfileReviewFlow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final ProfileRepository profileRepository;
    private final PreferenceRepository preferenceRepository;
    private final PrivacySettingRepository privacySettingRepository;
    private final ProfileVisibilityService profileVisibilityService;
    private final ProfileViewService profileViewService;
    private final OpsNotificationService opsNotificationService;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final OperationalSettingsService operationalSettingsService;
    private final ProfileReviewFlow profileReviewFlow;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final com.matrimonial.api.service.engagement.MatrimonyEngagementPolicyResolver engagementPolicies;
    private final com.matrimonial.api.service.engagement.CustomerAgentDirectory customerAgents;

    public ProfileResponse createProfile(String userId, CreateProfileRequest request) {
        if (profileRepository.existsByUserId(userId)) {
            throw new ProfileAlreadyExistsException();
        }
        validateAdult(request.getDateOfBirth());
        requireNoContactInfo(request.getAboutMe());

        Instant now = Instant.now();
        Profile profile = Profile.builder()
                .userId(userId)
                .fullName(request.getFullName())
                .gender(request.getGender())
                .dateOfBirth(request.getDateOfBirth())
                .maritalStatus(request.getMaritalStatus())
                .heightCm(request.getHeightCm())
                .community(request.getCommunity())
                .religion(request.getReligion())
                .motherTongue(request.getMotherTongue())
                .education(request.getEducation())
                .profession(request.getProfession())
                .annualIncome(Money.valueOf(request.getAnnualIncome()))
                .annualIncomeCurrency(Money.codeOf(request.getAnnualIncome()))
                .country(request.getCountry())
                .state(request.getState())
                .city(request.getCity())
                .aboutMe(request.getAboutMe())
                .diet(request.getDiet())
                .gothram(request.getGothram())
                .nakshatra(request.getNakshatra())
                .bodyType(request.getBodyType())
                .familyType(request.getFamilyType())
                .familyValues(request.getFamilyValues())
                .createdBy(request.getCreatedBy())
                .photoIds(List.of())
                .reviewStatus(initialReviewStatus())
                .referralCode(generateUniqueReferralCode())
                .createdAt(now)
                .updatedAt(now)
                .build();

        Profile saved = profileRepository.save(profile);

        preferenceRepository.save(Preference.builder()
                .profileId(saved.getId())
                .minAge(ProfileConstants.DEFAULT_MIN_PREFERENCE_AGE)
                .maxAge(ProfileConstants.DEFAULT_MAX_PREFERENCE_AGE)
                .preferredCommunities(List.of())
                .preferredLocations(List.of())
                .preferredEducation(List.of())
                .preferredProfessions(List.of())
                .preferredDiets(List.of())
                .preferredMaritalStatuses(List.of())
                .createdAt(now)
                .updatedAt(now)
                .build());

        privacySettingRepository.save(PrivacySetting.builder()
                .profileId(saved.getId())
                .contactInfoVisibility(DomainEnums.VisibilityLevel.MATCHES_ONLY)
                .fullProfileVisibility(DomainEnums.VisibilityLevel.MATCHES_ONLY)
                .createdAt(now)
                .updatedAt(now)
                .build());

        // Nothing is waiting in the queue when auto-approval is on, so don't page ops about it.
        if (saved.getReviewStatus() == DomainEnums.ReviewStatus.PENDING_REVIEW) {
            opsNotificationService.notify(DomainEnums.OpsNotificationType.PROFILE_PENDING_REVIEW,
                    saved.getFullName() + "'s profile is awaiting review", saved.getId());
            profileReviewFlow.submit(saved.getId());
        }

        return toResponse(saved);
    }

    /**
     * PENDING_REVIEW unless an operator has switched auto-approval on - see
     * OperationalSettings.autoApproveProfiles. Read live rather than cached so flipping the
     * setting takes effect on the very next registration.
     */
    private DomainEnums.ReviewStatus initialReviewStatus() {
        return operationalSettingsService.autoApproveProfiles()
                ? DomainEnums.ReviewStatus.APPROVED
                : DomainEnums.ReviewStatus.PENDING_REVIEW;
    }

    public ProfileResponse getOwnProfile(String userId) {
        return toResponse(findOwnProfileOrThrow(userId));
    }

    public ProfileResponse updateProfile(String userId, UpdateProfileRequest request) {
        Profile existing = findOwnProfileOrThrow(userId);
        validateAdult(request.getDateOfBirth());
        requireNoContactInfo(request.getAboutMe());
        // In an agent-led organization the agent verified the personal details; the customer edits the rest.
        if (engagementPolicies.forUser(userId).agentLed() && changesPersonalDetails(existing, request)) {
            throw new com.matrimonial.api.exception.PersonalDetailsLockedException();
        }

        existing.setFullName(request.getFullName());
        existing.setGender(request.getGender());
        existing.setDateOfBirth(request.getDateOfBirth());
        existing.setMaritalStatus(request.getMaritalStatus());
        existing.setHeightCm(request.getHeightCm());
        existing.setCommunity(request.getCommunity());
        existing.setReligion(request.getReligion());
        existing.setMotherTongue(request.getMotherTongue());
        existing.setEducation(request.getEducation());
        existing.setProfession(request.getProfession());
        existing.setAnnualIncome(Money.valueOf(request.getAnnualIncome()));
        existing.setAnnualIncomeCurrency(Money.codeOf(request.getAnnualIncome()));
        existing.setCountry(request.getCountry());
        existing.setState(request.getState());
        existing.setCity(request.getCity());
        existing.setAboutMe(request.getAboutMe());
        existing.setDiet(request.getDiet());
        existing.setGothram(request.getGothram());
        existing.setNakshatra(request.getNakshatra());
        existing.setBodyType(request.getBodyType());
        existing.setFamilyType(request.getFamilyType());
        existing.setFamilyValues(request.getFamilyValues());
        existing.setCreatedBy(request.getCreatedBy());
        existing.setUpdatedAt(Instant.now());

        return toResponse(profileRepository.save(existing));
    }

    /** True when the request would change the name, gender or date of birth the agent verified. */
    private static boolean changesPersonalDetails(Profile existing, UpdateProfileRequest request) {
        return !java.util.Objects.equals(existing.getFullName(), request.getFullName())
                || existing.getGender() != request.getGender()
                || !java.util.Objects.equals(existing.getDateOfBirth(), request.getDateOfBirth());
    }

    public OtherProfileResponse getOtherProfile(String viewerUserId, String targetProfileId) {
        Profile viewerProfile = findOwnProfileOrThrow(viewerUserId);
        Profile target = profileRepository.findById(targetProfileId).orElseThrow(ProfileNotFoundException::new);

        boolean isOwner = target.getId().equals(viewerProfile.getId());
        if (!isOwner && !organizationVisibility.canSee(viewerUserId, target)) {
            // A profile of another organization looks like one that does not exist.
            throw new ProfileNotFoundException();
        }
        if (!isOwner && target.getReviewStatus() != DomainEnums.ReviewStatus.APPROVED) {
            // Not found, not "pending"/"rejected" - don't leak that an under-review profile exists.
            throw new ProfileNotFoundException();
        }
        if (!isOwner && profileVisibilityService.isBlocked(target.getId(), viewerProfile.getId())) {
            // Same reasoning - a blocked profile looks identical to a nonexistent one.
            throw new ProfileNotFoundException();
        }
        if (!isOwner) {
            profileViewService.recordView(viewerProfile.getId(), target.getId());
        }

        boolean fullProfileVisible = profileVisibilityService.isFullProfileVisible(target.getId(), viewerProfile.getId());
        VerificationFlags verification = verification(target);

        OtherProfileResponse.OtherProfileResponseBuilder builder = OtherProfileResponse.builder()
                .id(target.getId())
                .fullName(target.getFullName())
                .gender(target.getGender())
                .age(AgeCalculator.age(target.getDateOfBirth()))
                .maritalStatus(target.getMaritalStatus())
                .city(target.getCity())
                .state(target.getState())
                .country(target.getCountry())
                .community(target.getCommunity())
                .religion(target.getReligion())
                .photoIds(target.getPhotoIds())
                .emailVerified(verification.emailVerified())
                .phoneVerified(verification.phoneVerified())
                .photoVerified(verification.photoVerified())
                .verificationLevel(verification.level())
                .fullProfileVisible(fullProfileVisible);

        if (fullProfileVisible) {
            builder.heightCm(target.getHeightCm())
                    .motherTongue(target.getMotherTongue())
                    .education(target.getEducation())
                    .profession(target.getProfession())
                    .annualIncome(Money.ofNullable(target.getAnnualIncome(), target.getAnnualIncomeCurrency()))
                    .aboutMe(target.getAboutMe())
                    .diet(target.getDiet())
                    .gothram(target.getGothram())
                    .nakshatra(target.getNakshatra())
                    .bodyType(target.getBodyType())
                    .familyType(target.getFamilyType())
                    .familyValues(target.getFamilyValues())
                    .createdBy(target.getCreatedBy());
        }

        if (!isOwner) {
            customerAgents.agentOf(target.getUserId()).ifPresent(agent -> builder.managingAgent(
                    new OtherProfileResponse.ManagingAgent(agent.agentUserId(), agentName(agent.agentUserId()),
                            agent.phoneNumber(), agent.email())));
        }

        return builder.build();
    }

    /** About-me is read by other customers, so it must not carry a phone number, e-mail address or link. */
    private static void requireNoContactInfo(String aboutMe) {
        if (com.matrimonial.api.util.ContactInfoDetector.containsContactInfo(aboutMe)) {
            throw new com.matrimonial.api.exception.ContactInfoNotAllowedException();
        }
    }

    /** The agent's display name: the name on their own profile, when they have one. */
    private String agentName(String agentUserId) {
        return profileRepository.findByUserId(agentUserId).map(Profile::getFullName).orElse(null);
    }

    public Profile findOwnProfileOrThrow(String userId) {
        return profileRepository.findByUserId(userId).orElseThrow(ProfileNotFoundException::new);
    }

    private String generateUniqueReferralCode() {
        for (int attempt = 0; attempt < ProfileConstants.MAX_REFERRAL_CODE_ATTEMPTS; attempt++) {
            String candidate = UUID.randomUUID().toString().replace("-", "")
                    .substring(0, ProfileConstants.REFERRAL_CODE_LENGTH).toUpperCase();
            if (!profileRepository.existsByReferralCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique referral code after " + ProfileConstants.MAX_REFERRAL_CODE_ATTEMPTS + " attempts");
    }

    private void validateAdult(LocalDate dateOfBirth) {
        if (AgeCalculator.age(dateOfBirth) < ProfileConstants.MINIMUM_AGE) {
            throw new InvalidProfileDataException("You must be at least " + ProfileConstants.MINIMUM_AGE + " years old",
                    "INVALID_PROFILE_DATA.tooYoung", new Object[]{ProfileConstants.MINIMUM_AGE});
        }
    }

    private record VerificationFlags(boolean emailVerified, boolean phoneVerified, boolean photoVerified,
                                      DomainEnums.ProfileVerificationLevel level) {
    }

    private VerificationFlags verification(Profile profile) {
        User user = userRepository.findById(profile.getUserId()).orElse(null);
        boolean emailVerified = user != null && user.isVerified();
        boolean phoneVerified = user != null && user.isPhoneVerified();
        boolean photoVerified = fileStorageService.hasAnyVerifiedPhoto(profile.getPhotoIds());
        return new VerificationFlags(emailVerified, phoneVerified, photoVerified,
                ProfileVerificationCalculator.level(emailVerified, photoVerified));
    }

    private ProfileResponse toResponse(Profile profile) {
        VerificationFlags verification = verification(profile);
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
                .diet(profile.getDiet())
                .gothram(profile.getGothram())
                .nakshatra(profile.getNakshatra())
                .bodyType(profile.getBodyType())
                .familyType(profile.getFamilyType())
                .familyValues(profile.getFamilyValues())
                .createdBy(profile.getCreatedBy())
                .photoIds(profile.getPhotoIds())
                .reviewStatus(profile.getReviewStatus())
                .referralCode(profile.getReferralCode())
                .completionPercentage(ProfileCompletionCalculator.percentage(profile))
                .emailVerified(verification.emailVerified())
                .phoneVerified(verification.phoneVerified())
                .photoVerified(verification.photoVerified())
                .verificationLevel(verification.level())
                .build();
    }
}
