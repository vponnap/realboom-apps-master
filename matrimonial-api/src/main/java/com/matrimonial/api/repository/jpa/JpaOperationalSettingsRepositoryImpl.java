package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.OperationalSettings;
import com.matrimonial.api.repository.OperationalSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaOperationalSettingsRepositoryImpl implements OperationalSettingsRepository {

    private final SpringDataOperationalSettingsJpaRepository springDataOperationalSettingsJpaRepository;
    private final OperationalSettingsEntityMapper operationalSettingsEntityMapper;

    @Override
    public OperationalSettings save(OperationalSettings settings) {
        var saved = springDataOperationalSettingsJpaRepository.save(operationalSettingsEntityMapper.toEntity(settings));
        return operationalSettingsEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<OperationalSettings> findById(String id) {
        return springDataOperationalSettingsJpaRepository.findById(id).map(operationalSettingsEntityMapper::toDomain);
    }
}
