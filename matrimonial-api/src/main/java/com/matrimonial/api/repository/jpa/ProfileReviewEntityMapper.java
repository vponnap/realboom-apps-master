package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ProfileReview;
import org.springframework.stereotype.Component;

@Component
class ProfileReviewEntityMapper {

    ProfileReviewEntity toEntity(ProfileReview profileReview) {
        if (profileReview == null) {
            return null;
        }
        return ProfileReviewEntity.builder()
                .id(profileReview.getId())
                .profileId(profileReview.getProfileId())
                .status(profileReview.getStatus())
                .reviewerUserId(profileReview.getReviewerUserId())
                .reviewedAt(profileReview.getReviewedAt())
                .notes(profileReview.getNotes())
                .createdAt(profileReview.getCreatedAt())
                .build();
    }

    ProfileReview toDomain(ProfileReviewEntity entity) {
        if (entity == null) {
            return null;
        }
        return ProfileReview.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .status(entity.getStatus())
                .reviewerUserId(entity.getReviewerUserId())
                .reviewedAt(entity.getReviewedAt())
                .notes(entity.getNotes())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
