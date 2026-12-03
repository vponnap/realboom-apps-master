package com.matrimonial.api.repository.mapper;


import com.matrimonial.api.util.AmountCurrency;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.repository.document.ProfileDocument;
import org.springframework.stereotype.Component;

@Component
public class ProfileMapper {

    public ProfileDocument toDocument(Profile profile) {
        if (profile == null) {
            return null;
        }
        return ProfileDocument.builder()
                .id(profile.getId())
                .userId(profile.getUserId())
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
                .annualIncome(profile.getAnnualIncome())
                .annualIncomeCurrency(AmountCurrency.of(profile.getAnnualIncome(), profile.getAnnualIncomeCurrency()))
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
                .createdAt(profile.getCreatedAt())
                .updatedAt(profile.getUpdatedAt())
                .build();
    }

    public Profile toDomain(ProfileDocument document) {
        if (document == null) {
            return null;
        }
        return Profile.builder()
                .id(document.getId())
                .userId(document.getUserId())
                .fullName(document.getFullName())
                .gender(document.getGender())
                .dateOfBirth(document.getDateOfBirth())
                .maritalStatus(document.getMaritalStatus())
                .heightCm(document.getHeightCm())
                .community(document.getCommunity())
                .religion(document.getReligion())
                .motherTongue(document.getMotherTongue())
                .education(document.getEducation())
                .profession(document.getProfession())
                .annualIncome(AmountCurrency.plain(document.getAnnualIncome()))
                .annualIncomeCurrency(AmountCurrency.stored(document.getAnnualIncomeCurrency(), document.getAnnualIncome()))
                .country(document.getCountry())
                .state(document.getState())
                .city(document.getCity())
                .aboutMe(document.getAboutMe())
                .diet(document.getDiet())
                .gothram(document.getGothram())
                .nakshatra(document.getNakshatra())
                .bodyType(document.getBodyType())
                .familyType(document.getFamilyType())
                .familyValues(document.getFamilyValues())
                .createdBy(document.getCreatedBy())
                .photoIds(document.getPhotoIds())
                .reviewStatus(document.getReviewStatus())
                .referralCode(document.getReferralCode())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
