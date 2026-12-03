package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PlatformConfigOption;
import com.matrimonial.api.repository.PlatformConfigOptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaPlatformConfigOptionRepositoryImpl implements PlatformConfigOptionRepository {

    private final SpringDataPlatformConfigOptionJpaRepository springDataPlatformConfigOptionJpaRepository;
    private final PlatformConfigOptionEntityMapper platformConfigOptionEntityMapper;

    @Override
    public PlatformConfigOption save(PlatformConfigOption option) {
        var saved = springDataPlatformConfigOptionJpaRepository.save(platformConfigOptionEntityMapper.toEntity(option));
        return platformConfigOptionEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<PlatformConfigOption> findById(String id) {
        return springDataPlatformConfigOptionJpaRepository.findById(id).map(platformConfigOptionEntityMapper::toDomain);
    }

    @Override
    public List<PlatformConfigOption> findByCategory(DomainEnums.ConfigCategory category) {
        return springDataPlatformConfigOptionJpaRepository.findByCategory(category).stream()
                .map(platformConfigOptionEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<PlatformConfigOption> findByCategoryAndActiveTrue(DomainEnums.ConfigCategory category) {
        return springDataPlatformConfigOptionJpaRepository.findByCategoryAndActiveTrue(category).stream()
                .map(platformConfigOptionEntityMapper::toDomain)
                .toList();
    }

    @Override
    public boolean existsByCategoryAndValueIgnoreCase(DomainEnums.ConfigCategory category, String value) {
        return springDataPlatformConfigOptionJpaRepository.existsByCategoryAndValueIgnoreCase(category, value);
    }
}
