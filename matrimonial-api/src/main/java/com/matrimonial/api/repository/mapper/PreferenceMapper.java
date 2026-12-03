package com.matrimonial.api.repository.mapper;


import com.matrimonial.api.util.AmountCurrency;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.repository.document.PreferenceDocument;
import org.springframework.stereotype.Component;

@Component
public class PreferenceMapper {

    public PreferenceDocument toDocument(Preference preference) {
        if (preference == null) {
            return null;
        }
        return PreferenceDocument.builder()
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

    public Preference toDomain(PreferenceDocument document) {
        if (document == null) {
            return null;
        }
        return Preference.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .minAge(document.getMinAge())
                .maxAge(document.getMaxAge())
                .preferredCommunities(document.getPreferredCommunities())
                .preferredLocations(document.getPreferredLocations())
                .preferredEducation(document.getPreferredEducation())
                .preferredProfessions(document.getPreferredProfessions())
                .preferredDiets(document.getPreferredDiets())
                .minHeightCm(document.getMinHeightCm())
                .maxHeightCm(document.getMaxHeightCm())
                .preferredMaritalStatuses(document.getPreferredMaritalStatuses())
                .minAnnualIncome(AmountCurrency.plain(document.getMinAnnualIncome()))
                .minAnnualIncomeCurrency(AmountCurrency.stored(document.getMinAnnualIncomeCurrency(), document.getMinAnnualIncome()))
                .maxAnnualIncome(AmountCurrency.plain(document.getMaxAnnualIncome()))
                .maxAnnualIncomeCurrency(AmountCurrency.stored(document.getMaxAnnualIncomeCurrency(), document.getMaxAnnualIncome()))
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
