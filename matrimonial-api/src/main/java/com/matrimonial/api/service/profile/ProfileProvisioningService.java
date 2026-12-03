package com.matrimonial.api.service.profile;

import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.exception.FranchiseAlreadySetException;
import com.matrimonial.api.exception.UnknownFranchiseCodeException;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.FranchiseLookupClient;
import com.matrimonial.api.service.referral.ReferralService;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.service.franchise.CustomerAttributionWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Creates the profile for an applicant whose onboarding was approved elsewhere, and records the referral they cited.
 * Uses the same {@link ProfileService#createProfile} as the app's own create-profile screen, so the profile gets the
 * same defaults, review status and validation.
 */
@Slf4j
@Service
public class ProfileProvisioningService {

    private final ProfileService profileService;
    private final ReferralService referralService;
    private final ProfileRepository profileRepository;
    private final FileStorageService fileStorageService;
    private final com.matrimonial.api.service.ops.ProfileReviewService profileReviews;
    private final com.matrimonial.api.service.identity.SelfRegistrationSettings selfRegistration;
    private final UserRepository userRepository;
    private final FranchiseLookupClient franchises;
    private final CustomerAttributionWriter attributions;

    /** Without telling the franchise service who brought the customer in. */
    public ProfileProvisioningService(ProfileService profileService, ReferralService referralService, ProfileRepository profileRepository,
                                      FileStorageService fileStorageService, com.matrimonial.api.service.ops.ProfileReviewService profileReviews,
                                      com.matrimonial.api.service.identity.SelfRegistrationSettings selfRegistration,
                                      UserRepository userRepository, FranchiseLookupClient franchises) {
        this(profileService, referralService, profileRepository, fileStorageService, profileReviews, selfRegistration, userRepository,
                franchises, CustomerAttributionWriter.NONE);
    }

    /** As above, telling the franchise service (the attribution owner) about the franchise and referral code the customer used. */
    @Autowired
    public ProfileProvisioningService(ProfileService profileService, ReferralService referralService, ProfileRepository profileRepository,
                                      FileStorageService fileStorageService, com.matrimonial.api.service.ops.ProfileReviewService profileReviews,
                                      com.matrimonial.api.service.identity.SelfRegistrationSettings selfRegistration,
                                      UserRepository userRepository, FranchiseLookupClient franchises, CustomerAttributionWriter attributions) {
        this.profileService = profileService;
        this.referralService = referralService;
        this.profileRepository = profileRepository;
        this.fileStorageService = fileStorageService;
        this.profileReviews = profileReviews;
        this.selfRegistration = selfRegistration;
        this.userRepository = userRepository;
        this.franchises = franchises;
        this.attributions = attributions;
    }

    /**
     * @throws com.matrimonial.api.exception.ProfileAlreadyExistsException (409) when the user already has a profile,
     *         which a retrying caller treats as success
     */
    public ProfileResponse provision(String userId, CreateProfileRequest profile, String referralCode) {
        return provision(userId, profile, referralCode, List.of());
    }

    /** As above, and each document in {@code photoDocumentIds} becomes a verified photo of the new profile. */
    public ProfileResponse provision(String userId, CreateProfileRequest profile, String referralCode, List<String> photoDocumentIds) {
        return provision(userId, profile, referralCode, photoDocumentIds, null);
    }

    /**
     * As above, and when {@code franchiseCode} is given the new customer is tagged with that franchise. The code is checked with
     * UAM before anything is created: an unknown code is rejected (400, so a typo is noticed) and an unreachable UAM is a 503,
     * never a silent skip. A customer already in a different franchise is never moved (400); the same franchise is a no-op.
     *
     * @throws com.matrimonial.api.exception.UnknownFranchiseCodeException (400) when the franchise service does not know the code
     * @throws com.matrimonial.api.exception.FranchiseAlreadySetException (400) when the customer belongs to another franchise
     */
    public ProfileResponse provision(String userId, CreateProfileRequest profile, String referralCode, List<String> photoDocumentIds,
                                     String franchiseCode) {
        String franchiseId = resolveFranchise(userId, franchiseCode);
        ProfileResponse created = profileService.createProfile(userId, profile);
        tagFranchise(userId, franchiseId);
        created = approveWithoutReviewIfConfigured(userId, created);
        addPhotos(userId, photoDocumentIds);
        String referrerUserId = null;
        try {
            referrerUserId = referralService.recordReferral(referralCode, userId).orElse(null);
        } catch (RuntimeException e) {
            // The profile exists; a referral that cannot be recorded must not fail the approval that is waiting on this.
            log.warn("Referral not recorded for userId={}: {}", userId, e.getMessage());
        }
        recordAttribution(userId, franchiseId, referrerUserId);
        return created;
    }

    /**
     * Tells the franchise service (the attribution owner, docs/FRANCHISE_PLAN.md step 6) the franchise and referrer the customer came
     * with, under the customer's organization. Best effort: the writer never throws.
     */
    private void recordAttribution(String userId, String franchiseId, String referrerUserId) {
        if (franchiseId == null && referrerUserId == null) {
            return;
        }
        String tenantId = userRepository.findById(userId).map(User::getTenantId).orElse(null);
        attributions.customerSignedUp(tenantId, userId, franchiseId, referrerUserId);
    }

    /** The franchise id the franchise service gives the code, or null when no code was given. Nothing is written here. */
    private String resolveFranchise(String userId, String franchiseCode) {
        if (franchiseCode == null || franchiseCode.isBlank()) {
            return null;
        }
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            // No local record: creating the profile reports that; there is nothing to tag.
            return null;
        }
        FranchiseLookupClient.FranchiseLookup lookup = franchises.lookupFranchise(franchiseCode.trim(), user.getTenantId());
        if (!lookup.found() || lookup.franchiseId() == null || lookup.franchiseId().isBlank()) {
            throw new UnknownFranchiseCodeException();
        }
        if (user.getFranchiseId() != null && !user.getFranchiseId().equals(lookup.franchiseId())) {
            throw new FranchiseAlreadySetException();
        }
        return lookup.franchiseId();
    }

    /** Sets the customer's franchise once the profile exists; a customer already in that franchise is left as it is. */
    private void tagFranchise(String userId, String franchiseId) {
        if (franchiseId == null) {
            return;
        }
        userRepository.findById(userId).filter(user -> user.getFranchiseId() == null).ifPresent(user -> {
            user.setFranchiseId(franchiseId);
            user.setUpdatedAt(Instant.now());
            userRepository.save(user);
            log.info("Customer {} added to franchise {}", userId, franchiseId);
        });
    }

    /**
     * With {@code app.self-registration.profile-review-required=false} a self-registered profile goes live at once instead of
     * waiting in Profile Review (Ops' step is then assigning a plan, not vouching for the person).
     */
    private ProfileResponse approveWithoutReviewIfConfigured(String userId, ProfileResponse created) {
        if (selfRegistration.profileReviewRequired() || created.getReviewStatus() != com.matrimonial.api.domain.DomainEnums.ReviewStatus.PENDING_REVIEW) {
            return created;
        }
        try {
            com.matrimonial.api.dto.ReviewDecisionRequest approval = new com.matrimonial.api.dto.ReviewDecisionRequest();
            approval.setNotes("Self-registered; no moderator review required");
            return profileReviews.approve(userId, created.getId(), approval);
        } catch (RuntimeException e) {
            // The profile exists and stays in the review queue; a failed shortcut must not fail the approval waiting on this.
            log.warn("Profile {} could not be approved without review: {}", created.getId(), e.getMessage());
            return created;
        }
    }

    /** A photo that cannot be taken over must not fail the approval waiting on this; the member can add one later. */
    private void addPhotos(String userId, List<String> photoDocumentIds) {
        if (photoDocumentIds == null || photoDocumentIds.isEmpty()) {
            return;
        }
        List<String> refs = new ArrayList<>();
        for (String documentId : photoDocumentIds) {
            try {
                refs.add(fileStorageService.adopt(documentId, userId, true));
            } catch (RuntimeException e) {
                log.warn("Onboarding photo {} not attached for userId={}: {}", documentId, userId, e.getMessage());
            }
        }
        if (refs.isEmpty()) {
            return;
        }
        profileRepository.findByUserId(userId).ifPresent(profile -> {
            List<String> photoIds = new ArrayList<>(profile.getPhotoIds() == null ? List.of() : profile.getPhotoIds());
            photoIds.addAll(refs);
            profile.setPhotoIds(photoIds);
            profile.setUpdatedAt(Instant.now());
            profileRepository.save(profile);
        });
    }
}
