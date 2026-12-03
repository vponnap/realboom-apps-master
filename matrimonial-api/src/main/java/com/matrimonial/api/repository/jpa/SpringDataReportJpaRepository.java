package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

interface SpringDataReportJpaRepository extends JpaRepository<ReportEntity, String> {
    List<ReportEntity> findByStatus(DomainEnums.ReportStatus status);
    Page<ReportEntity> findByStatus(DomainEnums.ReportStatus status, Pageable pageable);
    List<ReportEntity> findByReporterProfileId(String reporterProfileId);

    List<ReportEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
