package com.matrimonial.api.service.matching;

import com.matrimonial.api.domain.DismissedSuggestion;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.dto.MatchResponse;
import com.matrimonial.api.exception.InvalidSuggestionDismissalException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.DismissedSuggestionRepository;
import com.matrimonial.api.repository.PreferenceRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import com.matrimonial.api.util.AgeCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Weighted-sum candidate scoring per CLAUDE.md's matching rule: age-range fit,
 * location, community/religion, education/profession overlap, height-range fit,
 * marital-status match, and income floor/ceiling against the viewer's own Preference.
 * Plain scoring function over already-fetched domain objects, no ML, no separate
 * pipeline. All three newer factors are soft scoring inputs, not hard filters -
 * consistent with location/community/education already being soft-scored rather than
 * excluding candidates outright (only age is a hard filter, via the search criteria's
 * date-of-birth range). Weights/topN/candidatePoolSize are ops-tunable at runtime via
 * OperationalSettingsService rather than hardcoded here - see that class's Javadoc.
 */
@Service
@RequiredArgsConstructor
public class MatchingService {

    private final ProfileService profileService;
    private final PreferenceRepository preferenceRepository;
    private final ProfileRepository profileRepository;
    private final ProfileVisibilityService profileVisibilityService;
    private final OperationalSettingsService operationalSettingsService;
    private final DismissedSuggestionRepository dismissedSuggestionRepository;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    /**
     * Returns an empty list (not a 404) when the caller has no Profile yet or
     * hasn't set a Preference yet - "your matches" with neither in place is
     * genuinely "no matches yet", not a not-found error. Mirrors the same
     * missing-preference judgment call getMatchesForProfile's own doc already
     * describes for the batch digest job, applied here to the customer-facing
     * REST path too.
     */
    public List<MatchResponse> getMatches(String userId) {
        Profile viewerProfile;
        try {
            viewerProfile = profileService.findOwnProfileOrThrow(userId);
        } catch (ProfileNotFoundException e) {
            return List.of();
        }
        Preference preference = preferenceRepository.findByProfileId(viewerProfile.getId())
                .orElse(null);
        if (preference == null) {
            return List.of();
        }
        return getMatchesForProfile(viewerProfile, preference);
    }

    /**
     * Exposed separately (not just via getMatches(userId)) so a batch job iterating
     * profiles directly - e.g. the ops-triggered match-digest email send - can reuse
     * the exact same scoring without needing a userId round-trip per profile, and
     * can decide for itself how to handle a missing Preference row instead of getting
     * a misleading ProfileNotFoundException for what is really a missing-preference case.
     */
    public List<MatchResponse> getMatchesForProfile(Profile viewerProfile, Preference preference) {
        Set<String> blockedIds = profileVisibilityService.blockedRelatedProfileIds(viewerProfile.getId());
        Set<String> dismissedIds = dismissedProfileIds(viewerProfile.getId());

        ProfileSearchCriteria criteria = ProfileSearchCriteria.builder()
                .excludeProfileId(viewerProfile.getId())
                .gender(viewerProfile.getGender().opposite())
                .dateOfBirthFrom(preference.getMaxAge() == null ? null : LocalDate.now().minusYears(preference.getMaxAge() + 1L).plusDays(1))
                .dateOfBirthTo(preference.getMinAge() == null ? null : LocalDate.now().minusYears(preference.getMinAge()))
                .reviewStatus(DomainEnums.ReviewStatus.APPROVED)
                .build();

        List<Profile> candidates = profileRepository.search(criteria,
                PageRequest.of(0, operationalSettingsService.matchCandidatePoolSize())).getContent();

        // Only members of the viewer's own organization are suggested.
        String viewerTenant = organizationVisibility.tenantOf(viewerProfile.getUserId());
        return candidates.stream()
                .filter(candidate -> organizationVisibility.inTenant(viewerTenant, candidate))
                .filter(candidate -> !blockedIds.contains(candidate.getId()))
                // Filtered in memory, after the page is fetched - same deliberate trade-off
                // the block filter above already makes (see CLAUDE.md): a per-viewer
                // exclusion set has no business in backend-specific query code, and these
                // lists are small. Costs nothing here anyway, since the candidate pool is
                // deliberately over-fetched before being scored and cut to topN.
                .filter(candidate -> !dismissedIds.contains(candidate.getId()))
                .map(candidate -> toMatchResponse(candidate, score(candidate, preference)))
                .sorted(Comparator.comparingDouble(MatchResponse::getScore).reversed())
                .limit(operationalSettingsService.matchTopN())
                .toList();
    }

    /**
     * "Not interested": stops this profile being suggested to the viewer again. Idempotent -
     * dismissing an already-dismissed profile is a no-op rather than an error, since the
     * client's list may simply be a few seconds stale.
     *
     * Deliberately silent and one-directional: the other party is never told, keeps seeing
     * the viewer in their own suggestions, and can still send an interest. Someone who wants
     * a real, mutual cut-off wants Block, which is a different feature with different
     * consequences - see BlockService.
     */
    public void dismissSuggestion(String userId, String dismissedProfileId) {
        Profile viewerProfile = profileService.findOwnProfileOrThrow(userId);
        if (viewerProfile.getId().equals(dismissedProfileId)) {
            throw new InvalidSuggestionDismissalException();
        }
        if (profileRepository.findById(dismissedProfileId).isEmpty()) {
            throw new ProfileNotFoundException();
        }
        if (dismissedSuggestionRepository.existsByProfileIdAndDismissedProfileId(viewerProfile.getId(), dismissedProfileId)) {
            return;
        }
        dismissedSuggestionRepository.save(DismissedSuggestion.builder()
                .profileId(viewerProfile.getId())
                .dismissedProfileId(dismissedProfileId)
                .createdAt(Instant.now())
                .build());
    }

    /** Undo - what an "Undo" affordance on the client calls. Also idempotent. */
    public void restoreSuggestion(String userId, String dismissedProfileId) {
        Profile viewerProfile = profileService.findOwnProfileOrThrow(userId);
        dismissedSuggestionRepository.deleteByProfileIdAndDismissedProfileId(viewerProfile.getId(), dismissedProfileId);
    }

    private Set<String> dismissedProfileIds(String viewerProfileId) {
        return dismissedSuggestionRepository.findByProfileId(viewerProfileId).stream()
                .map(DismissedSuggestion::getDismissedProfileId)
                .collect(Collectors.toSet());
    }

    private double score(Profile candidate, Preference preference) {
        double score = operationalSettingsService.weightAge() * ageScore(candidate, preference)
                + operationalSettingsService.weightLocation() * locationScore(candidate, preference)
                + operationalSettingsService.weightCommunity() * communityScore(candidate, preference)
                + operationalSettingsService.weightEducationProfession() * educationProfessionScore(candidate, preference)
                + operationalSettingsService.weightHeight() * heightScore(candidate, preference)
                + operationalSettingsService.weightMaritalStatus() * maritalStatusScore(candidate, preference)
                + operationalSettingsService.weightIncome() * incomeScore(candidate, preference);
        return Math.round(score * 100.0 * 100.0) / 100.0;
    }

    private double ageScore(Profile candidate, Preference preference) {
        if (preference.getMinAge() == null || preference.getMaxAge() == null) {
            return 1.0;
        }
        double mid = (preference.getMinAge() + preference.getMaxAge()) / 2.0;
        double halfWidth = Math.max((preference.getMaxAge() - preference.getMinAge()) / 2.0, 0.5);
        double distance = Math.abs(AgeCalculator.age(candidate.getDateOfBirth()) - mid);
        return Math.max(0.0, 1.0 - (distance / halfWidth));
    }

    private double locationScore(Profile candidate, Preference preference) {
        List<String> preferredLocations = preference.getPreferredLocations();
        if (preferredLocations == null || preferredLocations.isEmpty()) {
            return 1.0;
        }
        if (containsIgnoreCase(preferredLocations, candidate.getCity())
                || containsIgnoreCase(preferredLocations, candidate.getState())) {
            return 1.0;
        }
        if (containsIgnoreCase(preferredLocations, candidate.getCountry())) {
            return 0.3;
        }
        return 0.0;
    }

    private double communityScore(Profile candidate, Preference preference) {
        List<String> preferredCommunities = preference.getPreferredCommunities();
        if (preferredCommunities == null || preferredCommunities.isEmpty()) {
            return 1.0;
        }
        return containsIgnoreCase(preferredCommunities, candidate.getCommunity())
                || containsIgnoreCase(preferredCommunities, candidate.getReligion()) ? 1.0 : 0.0;
    }

    private double educationProfessionScore(Profile candidate, Preference preference) {
        List<String> preferredEducation = preference.getPreferredEducation();
        List<String> preferredProfessions = preference.getPreferredProfessions();
        boolean noPreferenceSet = (preferredEducation == null || preferredEducation.isEmpty())
                && (preferredProfessions == null || preferredProfessions.isEmpty());
        if (noPreferenceSet) {
            return 1.0;
        }
        return containsIgnoreCase(preferredEducation, candidate.getEducation())
                || containsIgnoreCase(preferredProfessions, candidate.getProfession()) ? 1.0 : 0.0;
    }

    /**
     * Same distance-based softening as ageScore rather than a hard in/out cutoff -
     * someone an inch outside a height range is a near-miss, not a mismatch. A
     * candidate with no recorded height is scored neutrally (0.5) rather than
     * excluded, since height is commonly left blank.
     */
    private double heightScore(Profile candidate, Preference preference) {
        if (preference.getMinHeightCm() == null && preference.getMaxHeightCm() == null) {
            return 1.0;
        }
        if (candidate.getHeightCm() == null) {
            return 0.5;
        }
        int min = preference.getMinHeightCm() != null ? preference.getMinHeightCm() : preference.getMaxHeightCm();
        int max = preference.getMaxHeightCm() != null ? preference.getMaxHeightCm() : preference.getMinHeightCm();
        double mid = (min + max) / 2.0;
        double halfWidth = Math.max((max - min) / 2.0, 5.0);
        double distance = Math.abs(candidate.getHeightCm() - mid);
        return Math.max(0.0, 1.0 - (distance / halfWidth));
    }

    private double maritalStatusScore(Profile candidate, Preference preference) {
        List<DomainEnums.MaritalStatus> preferredMaritalStatuses = preference.getPreferredMaritalStatuses();
        if (preferredMaritalStatuses == null || preferredMaritalStatuses.isEmpty()) {
            return 1.0;
        }
        return preferredMaritalStatuses.contains(candidate.getMaritalStatus()) ? 1.0 : 0.0;
    }

    /**
     * A floor/ceiling check rather than a distance falloff - unlike age or height,
     * "at least X income" is typically a real requirement, not a soft target. A
     * candidate with no recorded income is scored neutrally (0.5) rather than
     * excluded, since income is commonly left blank or unverified.
     */
    private double incomeScore(Profile candidate, Preference preference) {
        if (preference.getMinAnnualIncome() == null && preference.getMaxAnnualIncome() == null) {
            return 1.0;
        }
        if (candidate.getAnnualIncome() == null) {
            return 0.5;
        }
        boolean aboveMin = preference.getMinAnnualIncome() == null || candidate.getAnnualIncome().compareTo(preference.getMinAnnualIncome()) >= 0;
        boolean belowMax = preference.getMaxAnnualIncome() == null || candidate.getAnnualIncome().compareTo(preference.getMaxAnnualIncome()) <= 0;
        return aboveMin && belowMax ? 1.0 : 0.0;
    }

    private boolean containsIgnoreCase(List<String> values, String target) {
        if (values == null || target == null) {
            return false;
        }
        return values.stream().anyMatch(target::equalsIgnoreCase);
    }

    private MatchResponse toMatchResponse(Profile profile, double score) {
        return MatchResponse.builder()
                .profileId(profile.getId())
                .fullName(profile.getFullName())
                .gender(profile.getGender())
                .age(AgeCalculator.age(profile.getDateOfBirth()))
                .city(profile.getCity())
                .state(profile.getState())
                .community(profile.getCommunity())
                .score(score)
                .primaryPhotoId(primaryPhotoId(profile))
                .build();
    }

    /** First photo id, or null when the profile has none. */
    private static String primaryPhotoId(Profile profile) {
        return profile == null || profile.getPhotoIds() == null || profile.getPhotoIds().isEmpty()
                ? null
                : profile.getPhotoIds().get(0);
    }
}
