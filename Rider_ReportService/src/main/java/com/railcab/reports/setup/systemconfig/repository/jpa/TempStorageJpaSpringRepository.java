package com.railcab.reports.setup.systemconfig.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.systemconfig.persistence.jpa.TempStorageEntity;

public interface TempStorageJpaSpringRepository extends JpaRepository<TempStorageEntity, String> {
}
