package com.matrimonial.api.repository.jpa;


import com.matrimonial.api.util.AmountCurrency;
import com.matrimonial.api.domain.Preference;
import org.springframework.stereotype.Component;

@Component
class PreferenceEntityMapper {

    PreferenceEntity toEntity(Preference preference) {
        if (preference == null) {
            return null;
        }
        return PreferenceEntity.builder()
                .id(preference.getId())
                .profileId(preference.getProfileId())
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
                .minAnnualIncome(preference.getMinAnnualIncome())
                .minAnnualIncomeCurrency(AmountCurrency.of(preference.getMinAnnualIncome(), preference.getMinAnnualIncomeCurrency()))
                .maxAnnualIncome(preference.getMaxAnnualIncome())
                .maxAnnualIncomeCurrency(AmountCurrency.of(preference.getMaxAnnualIncome(), preference.getMaxAnnualIncomeCurrency()))
                .createdAt(preference.getCreatedAt())
                .updatedAt(preference.getUpdatedAt())
                .build();
    }

    Preference toDomain(PreferenceEntity entity) {
        if (entity == null) {
            return null;
        }
        return Preference.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .minAge(entity.getMinAge())
                .maxAge(entity.getMaxAge())
                .preferredCommunities(entity.getPreferredCommunities())
                .preferredLocations(entity.getPreferredLocations())
                .preferredEducation(entity.getPreferredEducation())
                .preferredProfessions(entity.getPreferredProfessions())
                .preferredDiets(entity.getPreferredDiets())
                .minHeightCm(entity.getMinHeightCm())
                .maxHeightCm(entity.getMaxHeightCm())
                .preferredMaritalStatuses(entity.getPreferredMaritalStatuses())
                .minAnnualIncome(AmountCurrency.plain(entity.getMinAnnualIncome()))
                .minAnnualIncomeCurrency(AmountCurrency.stored(entity.getMinAnnualIncomeCurrency(), entity.getMinAnnualIncome()))
                .maxAnnualIncome(AmountCurrency.plain(entity.getMaxAnnualIncome()))
                .maxAnnualIncomeCurrency(AmountCurrency.stored(entity.getMaxAnnualIncomeCurrency(), entity.getMaxAnnualIncome()))
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
