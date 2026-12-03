package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.ProfileView;
import com.matrimonial.api.repository.ProfileViewRepository;
import com.matrimonial.api.repository.mapper.ProfileViewMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoProfileViewRepositoryImpl implements ProfileViewRepository {

    private final SpringDataProfileViewMongoRepository springDataProfileViewMongoRepository;
    private final ProfileViewMapper profileViewMapper;

    @Override
    public ProfileView save(ProfileView profileView) {
        var saved = springDataProfileViewMongoRepository.save(profileViewMapper.toDocument(profileView));
        return profileViewMapper.toDomain(saved);
    }

    @Override
    public Optional<ProfileView> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId) {
        return springDataProfileViewMongoRepository
                .findByViewerProfileIdAndViewedProfileId(viewerProfileId, viewedProfileId)
                .map(profileViewMapper::toDomain);
    }

    @Override
    public List<ProfileView> findByViewedProfileIdOrderByViewedAtDesc(String viewedProfileId) {
        return springDataProfileViewMongoRepository.findByViewedProfileIdOrderByViewedAtDesc(viewedProfileId).stream()
                .map(profileViewMapper::toDomain)
                .toList();
    }

    @Override
    public Page<ProfileView> findByViewedProfileId(String viewedProfileId, Pageable pageable) {
        return springDataProfileViewMongoRepository.findByViewedProfileId(viewedProfileId, pageable).map(profileViewMapper::toDomain);
    }

    @Override
    public long count() {
        return springDataProfileViewMongoRepository.count();
    }

    @Override
    public long countViewsOfProfileBetween(String viewedProfileId, java.time.Instant from, java.time.Instant to) {
        return springDataProfileViewMongoRepository.countByViewedProfileIdAndViewedAtGreaterThanEqualAndViewedAtLessThan(viewedProfileId, from, to);
    }
}
