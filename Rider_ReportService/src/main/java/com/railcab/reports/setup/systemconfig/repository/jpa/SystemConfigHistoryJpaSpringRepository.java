package com.railcab.reports.setup.systemconfig.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.systemconfig.persistence.jpa.SystemConfigHistoryEntity;

public interface SystemConfigHistoryJpaSpringRepository extends JpaRepository<SystemConfigHistoryEntity, String> {

    Optional<SystemConfigHistoryEntity> findByProductNameAndVersion(String productName, Integer version);
}
