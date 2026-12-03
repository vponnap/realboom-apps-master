package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataPlatformConfigOptionJpaRepository extends JpaRepository<PlatformConfigOptionEntity, String> {
    List<PlatformConfigOptionEntity> findByCategory(DomainEnums.ConfigCategory category);
    List<PlatformConfigOptionEntity> findByCategoryAndActiveTrue(DomainEnums.ConfigCategory category);
    boolean existsByCategoryAndValueIgnoreCase(DomainEnums.ConfigCategory category, String value);
}
