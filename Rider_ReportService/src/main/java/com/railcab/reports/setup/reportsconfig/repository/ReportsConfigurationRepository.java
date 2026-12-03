package com.railcab.reports.setup.reportsconfig.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;

/**
 * Store-agnostic port for {@link ReportsConfiguration} persistence. Implemented by
 * {@code ReportsConfigurationMongoRepositoryAdapter} (default) or
 * {@code ReportsConfigurationJpaRepositoryAdapter}, selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 */
public interface ReportsConfigurationRepository {

    ReportsConfiguration save(ReportsConfiguration config);

    ReportsConfiguration update(ReportsConfiguration config);

    Optional<ReportsConfiguration> findByIdNotDeleted(String id);

    Optional<ReportsConfiguration> findByProductName(String productName);

    Optional<ReportsConfiguration> findByProductNameAndReportCode(String productName, String reportCode);

    Optional<ReportsConfiguration> findByReportCode(String reportCode);

    Optional<ReportsConfiguration> findByProductNameAndOutputFileName(String productName, String outputFileName);

    Optional<ReportsConfiguration> findByProductNameActive(String productName);

    List<ReportsConfiguration> findAllNotDeleted();

    List<ReportsConfiguration> findAll();
}
