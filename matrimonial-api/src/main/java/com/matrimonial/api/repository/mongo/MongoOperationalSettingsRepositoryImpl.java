package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.OperationalSettings;
import com.matrimonial.api.repository.OperationalSettingsRepository;
import com.matrimonial.api.repository.mapper.OperationalSettingsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoOperationalSettingsRepositoryImpl implements OperationalSettingsRepository {

    private final SpringDataOperationalSettingsMongoRepository springDataOperationalSettingsMongoRepository;
    private final OperationalSettingsMapper operationalSettingsMapper;

    @Override
    public OperationalSettings save(OperationalSettings settings) {
        var saved = springDataOperationalSettingsMongoRepository.save(operationalSettingsMapper.toDocument(settings));
        return operationalSettingsMapper.toDomain(saved);
    }

    @Override
    public Optional<OperationalSettings> findById(String id) {
        return springDataOperationalSettingsMongoRepository.findById(id).map(operationalSettingsMapper::toDomain);
    }
}
