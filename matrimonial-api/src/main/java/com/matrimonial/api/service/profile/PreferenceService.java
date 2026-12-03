package com.matrimonial.api.service.profile;



import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.PreferenceRequest;
import com.matrimonial.api.dto.PreferenceResponse;
import com.matrimonial.api.exception.InvalidProfileDataException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.PreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class PreferenceService {

    private final ProfileService profileService;
    private final PreferenceRepository preferenceRepository;

    public PreferenceResponse getOwnPreference(String userId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        return toResponse(findPreferenceOrThrow(profile.getId()));
    }

    public PreferenceResponse updatePreference(String userId, PreferenceRequest request) {
        if (request.getMinAge() > request.getMaxAge()) {
            throw new InvalidProfileDataException("Minimum age must not be greater than maximum age", "INVALID_PROFILE_DATA.ageRangeInvalid");
        }
        if (request.getMinHeightCm() != null && request.getMaxHeightCm() != null && request.getMinHeightCm() > request.getMaxHeightCm()) {
            throw new InvalidProfileDataException("Minimum height must not be greater than maximum height", "INVALID_PROFILE_DATA.heightRangeInvalid");
        }
        if (request.getMinAnnualIncome() != null && request.getMaxAnnualIncome() != null && request.getMinAnnualIncome().value().compareTo(request.getMaxAnnualIncome().value()) > 0) {
            throw new InvalidProfileDataException("Minimum income must not be greater than maximum income", "INVALID_PROFILE_DATA.incomeRangeInvalid");
        }

        Profile profile = profileService.findOwnProfileOrThrow(userId);
        Preference existing = findPreferenceOrThrow(profile.getId());

        existing.setMinAge(request.getMinAge());
        existing.setMaxAge(request.getMaxAge());
        existing.setPreferredCommunities(request.getPreferredCommunities());
        existing.setPreferredLocations(request.getPreferredLocations());
        existing.setPreferredEducation(request.getPreferredEducation());
        existing.setPreferredProfessions(request.getPreferredProfessions());
        existing.setPreferredDiets(request.getPreferredDiets());
        existing.setMinHeightCm(request.getMinHeightCm());
        existing.setMaxHeightCm(request.getMaxHeightCm());
        existing.setPreferredMaritalStatuses(request.getPreferredMaritalStatuses());
        existing.setMinAnnualIncome(Money.valueOf(request.getMinAnnualIncome()));
        existing.setMinAnnualIncomeCurrency(Money.codeOf(request.getMinAnnualIncome()));
        existing.setMaxAnnualIncome(Money.valueOf(request.getMaxAnnualIncome()));
        existing.setMaxAnnualIncomeCurrency(Money.codeOf(request.getMaxAnnualIncome()));
        existing.setUpdatedAt(Instant.now());

        return toResponse(preferenceRepository.save(existing));
    }

    private Preference findPreferenceOrThrow(String profileId) {
        return preferenceRepository.findByProfileId(profileId).orElseThrow(ProfileNotFoundException::new);
    }

    private PreferenceResponse toResponse(Preference preference) {
        return PreferenceResponse.builder()
                .minAge(preference.getMinAge())
                .maxAge(preference.getMaxAge())
                .preferredCommunities(preference.getPreferredCommunities())
                .preferredLocations(preference.getPreferredLocations())
                .preferredEducation(preference.getPreferredEducation())
                .preferredProfessions(preference.getPreferredProfessions())
                .preferredDiets(preference.getPreferredDiets())
                .minHeightCm(preference.getMinHeightCm())
                .maxHeightCm(preference.getMaxHeightCm())
                .preferredMaritalStatuses(preference.getPreferredMaritalStatuses())
                .minAnnualIncome(Money.ofNullable(preference.getMinAnnualIncome(), preference.getMinAnnualIncomeCurrency()))
                .maxAnnualIncome(Money.ofNullable(preference.getMaxAnnualIncome(), preference.getMaxAnnualIncomeCurrency()))
                .build();
    }
}
