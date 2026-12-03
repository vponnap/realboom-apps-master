package com.railcab.reports.setup.systemconfig.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

/**
 * Store-agnostic port for {@link SystemConfiguration} persistence. Implemented by
 * {@code SystemConfigurationMongoRepositoryAdapter} (default) or
 * {@code SystemConfigurationJpaRepositoryAdapter}, selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 */
public interface SystemConfigurationRepository {

    SystemConfiguration save(SystemConfiguration config);

    SystemConfiguration update(SystemConfiguration config);

    Optional<SystemConfiguration> findByProductName(String productName);

    Optional<SystemConfiguration> findById(String id);

    Optional<SystemConfiguration> findByIdNotDeleted(String id);

    Optional<SystemConfiguration> findByProductNameNotDeleted(String productName);

    List<SystemConfiguration> findAllNotDeleted();

    List<SystemConfiguration> findAllByProductNameNotDeleted(String productName);

    Optional<SystemConfiguration> findByMerchantConfigEndpointActiveNotDeleted(String endpoint);

    List<SystemConfiguration> findAll();
}
