package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.PrivacySetting;
import com.matrimonial.api.repository.PrivacySettingRepository;
import com.matrimonial.api.repository.mapper.PrivacySettingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoPrivacySettingRepositoryImpl implements PrivacySettingRepository {

    private final SpringDataPrivacySettingMongoRepository springDataPrivacySettingMongoRepository;
    private final PrivacySettingMapper privacySettingMapper;

    @Override
    public PrivacySetting save(PrivacySetting privacySetting) {
        var saved = springDataPrivacySettingMongoRepository.save(privacySettingMapper.toDocument(privacySetting));
        return privacySettingMapper.toDomain(saved);
    }

    @Override
    public Optional<PrivacySetting> findByProfileId(String profileId) {
        return springDataPrivacySettingMongoRepository.findByProfileId(profileId).map(privacySettingMapper::toDomain);
    }
}
