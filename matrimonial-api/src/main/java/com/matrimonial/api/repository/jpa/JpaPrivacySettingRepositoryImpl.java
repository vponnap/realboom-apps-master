package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.PrivacySetting;
import com.matrimonial.api.repository.PrivacySettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaPrivacySettingRepositoryImpl implements PrivacySettingRepository {

    private final SpringDataPrivacySettingJpaRepository springDataPrivacySettingJpaRepository;
    private final PrivacySettingEntityMapper privacySettingEntityMapper;

    @Override
    public PrivacySetting save(PrivacySetting privacySetting) {
        var saved = springDataPrivacySettingJpaRepository.save(privacySettingEntityMapper.toEntity(privacySetting));
        return privacySettingEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<PrivacySetting> findByProfileId(String profileId) {
        return springDataPrivacySettingJpaRepository.findByProfileId(profileId).map(privacySettingEntityMapper::toDomain);
    }
}
