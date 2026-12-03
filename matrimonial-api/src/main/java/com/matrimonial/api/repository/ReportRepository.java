package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Report;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ReportRepository {
    Report save(Report report);
    Optional<Report> findById(String id);
    List<Report> findByStatus(DomainEnums.ReportStatus status);
    Page<Report> findByStatus(DomainEnums.ReportStatus status, Pageable pageable);
    List<Report> findByReporterProfileId(String reporterProfileId);

    /** Analytics: rows created in [from, to) - half-open so adjacent time buckets never double-count. */
    List<Report> findCreatedBetween(Instant from, Instant to);
}
