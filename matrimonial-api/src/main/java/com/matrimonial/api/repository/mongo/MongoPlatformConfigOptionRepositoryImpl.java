package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PlatformConfigOption;
import com.matrimonial.api.repository.PlatformConfigOptionRepository;
import com.matrimonial.api.repository.mapper.PlatformConfigOptionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoPlatformConfigOptionRepositoryImpl implements PlatformConfigOptionRepository {

    private final SpringDataPlatformConfigOptionMongoRepository springDataPlatformConfigOptionMongoRepository;
    private final PlatformConfigOptionMapper platformConfigOptionMapper;

    @Override
    public PlatformConfigOption save(PlatformConfigOption option) {
        var saved = springDataPlatformConfigOptionMongoRepository.save(platformConfigOptionMapper.toDocument(option));
        return platformConfigOptionMapper.toDomain(saved);
    }

    @Override
    public Optional<PlatformConfigOption> findById(String id) {
        return springDataPlatformConfigOptionMongoRepository.findById(id).map(platformConfigOptionMapper::toDomain);
    }

    @Override
    public List<PlatformConfigOption> findByCategory(DomainEnums.ConfigCategory category) {
        return springDataPlatformConfigOptionMongoRepository.findByCategory(category).stream()
                .map(platformConfigOptionMapper::toDomain)
                .toList();
    }

    @Override
    public List<PlatformConfigOption> findByCategoryAndActiveTrue(DomainEnums.ConfigCategory category) {
        return springDataPlatformConfigOptionMongoRepository.findByCategoryAndActiveTrue(category).stream()
                .map(platformConfigOptionMapper::toDomain)
                .toList();
    }

    @Override
    public boolean existsByCategoryAndValueIgnoreCase(DomainEnums.ConfigCategory category, String value) {
        return springDataPlatformConfigOptionMongoRepository.existsByCategoryAndValueIgnoreCase(category, value);
    }
}
