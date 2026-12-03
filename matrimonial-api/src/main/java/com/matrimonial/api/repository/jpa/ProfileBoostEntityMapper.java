package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ProfileBoost;
import org.springframework.stereotype.Component;

@Component
class ProfileBoostEntityMapper {

    ProfileBoostEntity toEntity(ProfileBoost boost) {
        if (boost == null) {
            return null;
        }
        return ProfileBoostEntity.builder()
                .id(boost.getId())
                .profileId(boost.getProfileId())
                .boostedUntil(boost.getBoostedUntil())
                .updatedAt(boost.getUpdatedAt())
                .build();
    }

    ProfileBoost toDomain(ProfileBoostEntity entity) {
        if (entity == null) {
            return null;
        }
        return ProfileBoost.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .boostedUntil(entity.getBoostedUntil())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
