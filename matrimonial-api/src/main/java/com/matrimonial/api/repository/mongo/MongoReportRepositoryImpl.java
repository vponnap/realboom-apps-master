package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Report;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.mapper.ReportMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoReportRepositoryImpl implements ReportRepository {

    private final SpringDataReportMongoRepository springDataReportMongoRepository;
    private final ReportMapper reportMapper;

    @Override
    public Report save(Report report) {
        var saved = springDataReportMongoRepository.save(reportMapper.toDocument(report));
        return reportMapper.toDomain(saved);
    }

    @Override
    public Optional<Report> findById(String id) {
        return springDataReportMongoRepository.findById(id).map(reportMapper::toDomain);
    }

    @Override
    public List<Report> findByStatus(DomainEnums.ReportStatus status) {
        return springDataReportMongoRepository.findByStatus(status).stream()
                .map(reportMapper::toDomain)
                .toList();
    }

    @Override
    public Page<Report> findByStatus(DomainEnums.ReportStatus status, Pageable pageable) {
        return springDataReportMongoRepository.findByStatus(status, pageable).map(reportMapper::toDomain);
    }

    @Override
    public List<Report> findByReporterProfileId(String reporterProfileId) {
        return springDataReportMongoRepository.findByReporterProfileId(reporterProfileId).stream()
                .map(reportMapper::toDomain)
                .toList();
    }

    @Override
    public List<Report> findCreatedBetween(Instant from, Instant to) {
        return springDataReportMongoRepository.findCreatedBetween(from, to).stream()
                .map(reportMapper::toDomain)
                .toList();
    }
}
