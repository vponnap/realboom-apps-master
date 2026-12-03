package com.matrimonial.api.repository.jpa;


import com.matrimonial.api.util.AmountCurrency;
import com.matrimonial.api.domain.Profile;
import org.springframework.stereotype.Component;

@Component
class ProfileEntityMapper {

    ProfileEntity toEntity(Profile profile) {
        if (profile == null) {
            return null;
        }
        return ProfileEntity.builder()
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

    Profile toDomain(ProfileEntity entity) {
        if (entity == null) {
            return null;
        }
        return Profile.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .fullName(entity.getFullName())
                .gender(entity.getGender())
                .dateOfBirth(entity.getDateOfBirth())
                .maritalStatus(entity.getMaritalStatus())
                .heightCm(entity.getHeightCm())
                .community(entity.getCommunity())
                .religion(entity.getReligion())
                .motherTongue(entity.getMotherTongue())
                .education(entity.getEducation())
                .profession(entity.getProfession())
                .annualIncome(AmountCurrency.plain(entity.getAnnualIncome()))
                .annualIncomeCurrency(AmountCurrency.stored(entity.getAnnualIncomeCurrency(), entity.getAnnualIncome()))
                .country(entity.getCountry())
                .state(entity.getState())
                .city(entity.getCity())
                .aboutMe(entity.getAboutMe())
                .diet(entity.getDiet())
                .gothram(entity.getGothram())
                .nakshatra(entity.getNakshatra())
                .bodyType(entity.getBodyType())
                .familyType(entity.getFamilyType())
                .familyValues(entity.getFamilyValues())
                .createdBy(entity.getCreatedBy())
                .photoIds(entity.getPhotoIds())
                .reviewStatus(entity.getReviewStatus())
                .referralCode(entity.getReferralCode())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
