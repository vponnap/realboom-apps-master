package com.matrimonial.api.repository;

import com.matrimonial.api.domain.ProfileReview;

import java.util.List;

public interface ProfileReviewRepository {
    ProfileReview save(ProfileReview profileReview);

    List<ProfileReview> findByProfileIdOrderByCreatedAtDesc(String profileId);
}
