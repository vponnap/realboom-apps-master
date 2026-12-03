package com.railcab.reports.setup.reportsconfig.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.reportsconfig.persistence.jpa.ReportSpecHistoryEntity;

public interface ReportSpecHistoryJpaSpringRepository extends JpaRepository<ReportSpecHistoryEntity, String> {

    Optional<ReportSpecHistoryEntity> findByReportCodeAndVersion(String reportCode, Integer version);

    Optional<ReportSpecHistoryEntity> findByReportCodeAndProductNameAndVersion(String reportCode, String productName,
            Integer version);
}
