package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PlatformConfigOption;

import java.util.List;
import java.util.Optional;

public interface PlatformConfigOptionRepository {
    PlatformConfigOption save(PlatformConfigOption option);
    Optional<PlatformConfigOption> findById(String id);
    List<PlatformConfigOption> findByCategory(DomainEnums.ConfigCategory category);
    List<PlatformConfigOption> findByCategoryAndActiveTrue(DomainEnums.ConfigCategory category);
    boolean existsByCategoryAndValueIgnoreCase(DomainEnums.ConfigCategory category, String value);
}
