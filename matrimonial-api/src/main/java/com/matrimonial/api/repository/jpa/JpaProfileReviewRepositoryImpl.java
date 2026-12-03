package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ProfileReview;
import com.matrimonial.api.repository.ProfileReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaProfileReviewRepositoryImpl implements ProfileReviewRepository {

    private final SpringDataProfileReviewJpaRepository springDataProfileReviewJpaRepository;
    private final ProfileReviewEntityMapper profileReviewEntityMapper;

    @Override
    public ProfileReview save(ProfileReview profileReview) {
        var saved = springDataProfileReviewJpaRepository.save(profileReviewEntityMapper.toEntity(profileReview));
        return profileReviewEntityMapper.toDomain(saved);
    }

    @Override
    public List<ProfileReview> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataProfileReviewJpaRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(profileReviewEntityMapper::toDomain)
                .toList();
    }
}
