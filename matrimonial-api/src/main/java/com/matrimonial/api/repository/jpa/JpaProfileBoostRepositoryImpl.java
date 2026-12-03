package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ProfileBoost;
import com.matrimonial.api.repository.ProfileBoostRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaProfileBoostRepositoryImpl implements ProfileBoostRepository {

    private final SpringDataProfileBoostJpaRepository springDataProfileBoostJpaRepository;
    private final ProfileBoostEntityMapper profileBoostEntityMapper;

    @Override
    public ProfileBoost save(ProfileBoost profileBoost) {
        var saved = springDataProfileBoostJpaRepository.save(profileBoostEntityMapper.toEntity(profileBoost));
        return profileBoostEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<ProfileBoost> findByProfileId(String profileId) {
        return springDataProfileBoostJpaRepository.findByProfileId(profileId).map(profileBoostEntityMapper::toDomain);
    }

    @Override
    public List<ProfileBoost> findByProfileIdIn(Collection<String> profileIds) {
        return springDataProfileBoostJpaRepository.findByProfileIdIn(profileIds).stream()
                .map(profileBoostEntityMapper::toDomain)
                .toList();
    }
}
