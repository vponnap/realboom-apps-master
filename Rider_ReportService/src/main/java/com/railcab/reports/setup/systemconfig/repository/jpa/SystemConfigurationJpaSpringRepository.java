package com.railcab.reports.setup.systemconfig.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.systemconfig.persistence.jpa.SystemConfigurationEntity;

public interface SystemConfigurationJpaSpringRepository extends JpaRepository<SystemConfigurationEntity, String> {

    Optional<SystemConfigurationEntity> findByProductName(String productName);

    Optional<SystemConfigurationEntity> findByIdAndIsDeleted(String id, Boolean isDeleted);

    Optional<SystemConfigurationEntity> findByProductNameAndIsDeleted(String productName, Boolean isDeleted);

    List<SystemConfigurationEntity> findByIsDeleted(Boolean isDeleted);

    List<SystemConfigurationEntity> findByProductNameAndIsDeletedNot(String productName, Boolean isDeleted);

    Optional<SystemConfigurationEntity> findByMerchantConfigEndpointAndIsDeletedAndActive(
            String merchantConfigEndpoint, Boolean isDeleted, Boolean active);
}
