package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.ProfileReview;
import com.matrimonial.api.repository.ProfileReviewRepository;
import com.matrimonial.api.repository.mapper.ProfileReviewMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoProfileReviewRepositoryImpl implements ProfileReviewRepository {

    private final SpringDataProfileReviewMongoRepository springDataProfileReviewMongoRepository;
    private final ProfileReviewMapper profileReviewMapper;

    @Override
    public ProfileReview save(ProfileReview profileReview) {
        var saved = springDataProfileReviewMongoRepository.save(profileReviewMapper.toDocument(profileReview));
        return profileReviewMapper.toDomain(saved);
    }

    @Override
    public List<ProfileReview> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataProfileReviewMongoRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(profileReviewMapper::toDomain)
                .toList();
    }
}
