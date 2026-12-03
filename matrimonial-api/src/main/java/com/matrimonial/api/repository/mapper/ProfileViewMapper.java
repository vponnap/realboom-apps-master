package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.ProfileView;
import com.matrimonial.api.repository.document.ProfileViewDocument;
import org.springframework.stereotype.Component;

@Component
public class ProfileViewMapper {

    public ProfileViewDocument toDocument(ProfileView profileView) {
        if (profileView == null) return null;
        return ProfileViewDocument.builder()
                .id(profileView.getId())
                .viewerProfileId(profileView.getViewerProfileId())
                .viewedProfileId(profileView.getViewedProfileId())
                .viewedAt(profileView.getViewedAt())
                .build();
    }

    public ProfileView toDomain(ProfileViewDocument document) {
        if (document == null) return null;
        return ProfileView.builder()
                .id(document.getId())
                .viewerProfileId(document.getViewerProfileId())
                .viewedProfileId(document.getViewedProfileId())
                .viewedAt(document.getViewedAt())
                .build();
    }
}
