package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Report;
import com.matrimonial.api.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaReportRepositoryImpl implements ReportRepository {

    private final SpringDataReportJpaRepository springDataReportJpaRepository;
    private final ReportEntityMapper reportEntityMapper;

    @Override
    public Report save(Report report) {
        var saved = springDataReportJpaRepository.save(reportEntityMapper.toEntity(report));
        return reportEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<Report> findById(String id) {
        return springDataReportJpaRepository.findById(id).map(reportEntityMapper::toDomain);
    }

    @Override
    public List<Report> findByStatus(DomainEnums.ReportStatus status) {
        return springDataReportJpaRepository.findByStatus(status).stream()
                .map(reportEntityMapper::toDomain)
                .toList();
    }

    @Override
    public Page<Report> findByStatus(DomainEnums.ReportStatus status, Pageable pageable) {
        return springDataReportJpaRepository.findByStatus(status, pageable).map(reportEntityMapper::toDomain);
    }

    @Override
    public List<Report> findByReporterProfileId(String reporterProfileId) {
        return springDataReportJpaRepository.findByReporterProfileId(reporterProfileId).stream()
                .map(reportEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Report> findCreatedBetween(Instant from, Instant to) {
        return springDataReportJpaRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to).stream()
                .map(reportEntityMapper::toDomain)
                .toList();
    }
}
