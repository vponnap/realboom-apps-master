package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.repository.PreferenceRepository;
import com.matrimonial.api.repository.mapper.PreferenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoPreferenceRepositoryImpl implements PreferenceRepository {

    private final SpringDataPreferenceMongoRepository springDataPreferenceMongoRepository;
    private final PreferenceMapper preferenceMapper;

    @Override
    public Preference save(Preference preference) {
        var saved = springDataPreferenceMongoRepository.save(preferenceMapper.toDocument(preference));
        return preferenceMapper.toDomain(saved);
    }

    @Override
    public Optional<Preference> findByProfileId(String profileId) {
        return springDataPreferenceMongoRepository.findByProfileId(profileId).map(preferenceMapper::toDomain);
    }
}
