package com.railcab.reports.setup.reportsconfig.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.reportsconfig.persistence.jpa.ReportsConfigurationEntity;

public interface ReportsConfigurationJpaSpringRepository extends JpaRepository<ReportsConfigurationEntity, String> {

    Optional<ReportsConfigurationEntity> findByIdAndIsDeletedNot(String id, Boolean isDeleted);

    Optional<ReportsConfigurationEntity> findByProductNameAndIsDeleted(String productName, Boolean isDeleted);

    List<ReportsConfigurationEntity> findByProductName(String productName);

    List<ReportsConfigurationEntity> findByIsDeletedNot(Boolean isDeleted);
}
