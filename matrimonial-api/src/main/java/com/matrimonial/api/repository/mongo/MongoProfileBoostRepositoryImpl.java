package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.ProfileBoost;
import com.matrimonial.api.repository.ProfileBoostRepository;
import com.matrimonial.api.repository.mapper.ProfileBoostMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoProfileBoostRepositoryImpl implements ProfileBoostRepository {

    private final SpringDataProfileBoostMongoRepository springDataProfileBoostMongoRepository;
    private final ProfileBoostMapper profileBoostMapper;

    @Override
    public ProfileBoost save(ProfileBoost profileBoost) {
        var saved = springDataProfileBoostMongoRepository.save(profileBoostMapper.toDocument(profileBoost));
        return profileBoostMapper.toDomain(saved);
    }

    @Override
    public Optional<ProfileBoost> findByProfileId(String profileId) {
        return springDataProfileBoostMongoRepository.findByProfileId(profileId).map(profileBoostMapper::toDomain);
    }

    @Override
    public List<ProfileBoost> findByProfileIdIn(Collection<String> profileIds) {
        return springDataProfileBoostMongoRepository.findByProfileIdIn(profileIds).stream()
                .map(profileBoostMapper::toDomain)
                .toList();
    }
}
