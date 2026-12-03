package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.repository.PreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaPreferenceRepositoryImpl implements PreferenceRepository {

    private final SpringDataPreferenceJpaRepository springDataPreferenceJpaRepository;
    private final PreferenceEntityMapper preferenceEntityMapper;

    @Override
    public Preference save(Preference preference) {
        var saved = springDataPreferenceJpaRepository.save(preferenceEntityMapper.toEntity(preference));
        return preferenceEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<Preference> findByProfileId(String profileId) {
        return springDataPreferenceJpaRepository.findByProfileId(profileId).map(preferenceEntityMapper::toDomain);
    }
}
