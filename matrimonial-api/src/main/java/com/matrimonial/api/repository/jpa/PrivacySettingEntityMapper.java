package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.PrivacySetting;
import org.springframework.stereotype.Component;

@Component
class PrivacySettingEntityMapper {

    PrivacySettingEntity toEntity(PrivacySetting privacySetting) {
        if (privacySetting == null) {
            return null;
        }
        return PrivacySettingEntity.builder()
                .id(privacySetting.getId())
                .profileId(privacySetting.getProfileId())
                .contactInfoVisibility(privacySetting.getContactInfoVisibility())
                .fullProfileVisibility(privacySetting.getFullProfileVisibility())
                .createdAt(privacySetting.getCreatedAt())
                .updatedAt(privacySetting.getUpdatedAt())
                .build();
    }

    PrivacySetting toDomain(PrivacySettingEntity entity) {
        if (entity == null) {
            return null;
        }
        return PrivacySetting.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .contactInfoVisibility(entity.getContactInfoVisibility())
                .fullProfileVisibility(entity.getFullProfileVisibility())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
