package com.railcab.config.city.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.railcab.config.city.persistence.ConfigCity;

/** Spring Data repository behind {@link ConfigCityJpaAdapter}. */
public interface ConfigCityJpaRepository extends JpaRepository<ConfigCity, Long>, JpaSpecificationExecutor<ConfigCity> {

    Optional<ConfigCity> findByCodeAndTenantId(String code, String tenantId);

    Optional<ConfigCity> findByCodeAndTenantIdIsNull(String code);
}
