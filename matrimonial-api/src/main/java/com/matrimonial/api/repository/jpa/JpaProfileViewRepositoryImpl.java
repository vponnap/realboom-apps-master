package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ProfileView;
import com.matrimonial.api.repository.ProfileViewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaProfileViewRepositoryImpl implements ProfileViewRepository {

    private final SpringDataProfileViewJpaRepository springDataProfileViewJpaRepository;
    private final ProfileViewEntityMapper profileViewEntityMapper;

    @Override
    public ProfileView save(ProfileView profileView) {
        var saved = springDataProfileViewJpaRepository.save(profileViewEntityMapper.toEntity(profileView));
        return profileViewEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<ProfileView> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId) {
        return springDataProfileViewJpaRepository
                .findByViewerProfileIdAndViewedProfileId(viewerProfileId, viewedProfileId)
                .map(profileViewEntityMapper::toDomain);
    }

    @Override
    public List<ProfileView> findByViewedProfileIdOrderByViewedAtDesc(String viewedProfileId) {
        return springDataProfileViewJpaRepository.findByViewedProfileIdOrderByViewedAtDesc(viewedProfileId).stream()
                .map(profileViewEntityMapper::toDomain)
                .toList();
    }

    @Override
    public Page<ProfileView> findByViewedProfileId(String viewedProfileId, Pageable pageable) {
        return springDataProfileViewJpaRepository.findByViewedProfileId(viewedProfileId, pageable).map(profileViewEntityMapper::toDomain);
    }

    @Override
    public long count() {
        return springDataProfileViewJpaRepository.count();
    }

    @Override
    public long countViewsOfProfileBetween(String viewedProfileId, java.time.Instant from, java.time.Instant to) {
        return springDataProfileViewJpaRepository.countByViewedProfileIdAndViewedAtGreaterThanEqualAndViewedAtLessThan(viewedProfileId, from, to);
    }
}
