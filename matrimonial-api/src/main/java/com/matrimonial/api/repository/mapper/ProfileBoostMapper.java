package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.ProfileBoost;
import com.matrimonial.api.repository.document.ProfileBoostDocument;
import org.springframework.stereotype.Component;

@Component
public class ProfileBoostMapper {

    public ProfileBoostDocument toDocument(ProfileBoost boost) {
        if (boost == null) {
            return null;
        }
        return ProfileBoostDocument.builder()
                .id(boost.getId())
                .profileId(boost.getProfileId())
                .boostedUntil(boost.getBoostedUntil())
                .updatedAt(boost.getUpdatedAt())
                .build();
    }

    public ProfileBoost toDomain(ProfileBoostDocument document) {
        if (document == null) {
            return null;
        }
        return ProfileBoost.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .boostedUntil(document.getBoostedUntil())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
