package com.railcab.reports.setup.reportsconfig.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.persistence.jpa.ReportSpecHistoryEntity;
import com.railcab.reports.setup.reportsconfig.repository.ReportSpecHistoryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class ReportSpecHistoryJpaRepositoryAdapter implements ReportSpecHistoryRepository {

    private final ReportSpecHistoryJpaSpringRepository springRepository;

    public ReportSpecHistoryJpaRepositoryAdapter(ReportSpecHistoryJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReportSpecHistory save(ReportSpecHistory history) {
        return toDomain(springRepository.save(toEntity(history)));
    }

    @Override
    public Optional<ReportSpecHistory> findByReportCodeAndVersion(String reportCode, Integer version) {
        return springRepository.findByReportCodeAndVersion(reportCode, version).map(this::toDomain);
    }

    @Override
    public Optional<ReportSpecHistory> findByReportCodeAndProductNameAndVersion(String reportCode, String productName,
            Integer version) {
        return springRepository.findByReportCodeAndProductNameAndVersion(reportCode, productName, version)
                .map(this::toDomain);
    }

    private ReportSpecHistory toDomain(ReportSpecHistoryEntity entity) {
        ReportSpecHistory history = new ReportSpecHistory();
        history.setReportCode(entity.getReportCode());
        history.setProductName(entity.getProductName());
        history.setVersion(entity.getVersion());
        history.setSnapshotJson(entity.getSnapshotJson());
        history.setChangedBy(entity.getChangedBy());
        history.setChangedAt(entity.getChangedAt());
        history.setChangeReason(entity.getChangeReason());
        return history;
    }

    private ReportSpecHistoryEntity toEntity(ReportSpecHistory history) {
        ReportSpecHistoryEntity entity = new ReportSpecHistoryEntity();
        entity.setReportCode(history.getReportCode());
        entity.setProductName(history.getProductName());
        entity.setVersion(history.getVersion());
        entity.setSnapshotJson(history.getSnapshotJson());
        entity.setChangedBy(history.getChangedBy());
        entity.setChangedAt(history.getChangedAt());
        entity.setChangeReason(history.getChangeReason());
        return entity;
    }
}
