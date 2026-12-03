package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.ProfileReview;
import com.matrimonial.api.repository.document.ProfileReviewDocument;
import org.springframework.stereotype.Component;

@Component
public class ProfileReviewMapper {

    public ProfileReviewDocument toDocument(ProfileReview profileReview) {
        if (profileReview == null) {
            return null;
        }
        return ProfileReviewDocument.builder()
                .id(profileReview.getId())
                .profileId(profileReview.getProfileId())
                .status(profileReview.getStatus())
                .reviewerUserId(profileReview.getReviewerUserId())
                .reviewedAt(profileReview.getReviewedAt())
                .notes(profileReview.getNotes())
                .createdAt(profileReview.getCreatedAt())
                .build();
    }

    public ProfileReview toDomain(ProfileReviewDocument document) {
        if (document == null) {
            return null;
        }
        return ProfileReview.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .status(document.getStatus())
                .reviewerUserId(document.getReviewerUserId())
                .reviewedAt(document.getReviewedAt())
                .notes(document.getNotes())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
