package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.PrivacySetting;
import com.matrimonial.api.repository.document.PrivacySettingDocument;
import org.springframework.stereotype.Component;

@Component
public class PrivacySettingMapper {

    public PrivacySettingDocument toDocument(PrivacySetting privacySetting) {
        if (privacySetting == null) {
            return null;
        }
        return PrivacySettingDocument.builder()
                .id(privacySetting.getId())
                .profileId(privacySetting.getProfileId())
                .contactInfoVisibility(privacySetting.getContactInfoVisibility())
                .fullProfileVisibility(privacySetting.getFullProfileVisibility())
                .createdAt(privacySetting.getCreatedAt())
                .updatedAt(privacySetting.getUpdatedAt())
                .build();
    }

    public PrivacySetting toDomain(PrivacySettingDocument document) {
        if (document == null) {
            return null;
        }
        return PrivacySetting.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .contactInfoVisibility(document.getContactInfoVisibility())
                .fullProfileVisibility(document.getFullProfileVisibility())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
