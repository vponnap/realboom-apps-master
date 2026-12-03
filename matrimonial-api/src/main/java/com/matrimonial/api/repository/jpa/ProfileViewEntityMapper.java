package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ProfileView;
import org.springframework.stereotype.Component;

@Component
class ProfileViewEntityMapper {

    ProfileViewEntity toEntity(ProfileView profileView) {
        if (profileView == null) return null;
        return ProfileViewEntity.builder()
                .id(profileView.getId())
                .viewerProfileId(profileView.getViewerProfileId())
                .viewedProfileId(profileView.getViewedProfileId())
                .viewedAt(profileView.getViewedAt())
                .build();
    }

    ProfileView toDomain(ProfileViewEntity entity) {
        if (entity == null) return null;
        return ProfileView.builder()
                .id(entity.getId())
                .viewerProfileId(entity.getViewerProfileId())
                .viewedProfileId(entity.getViewedProfileId())
                .viewedAt(entity.getViewedAt())
                .build();
    }
}
