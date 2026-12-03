package com.railcab.reports.setup.reportsconfig.repository;

import java.util.Optional;

import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;

/**
 * Store-agnostic port for {@link ReportSpecHistory} persistence.
 *
 * <p>Note: {@code ReportConfigurationServiceHelperImpl.findHistory} previously queried the wrong
 * Mongo field path ({@code reportSpecifications.reportCode}, a path that only exists on
 * {@code ReportsConfiguration} documents, not {@code ReportSpecHistory}) and so always returned
 * null in production. {@link #findByReportCodeAndVersion} implements the query this method was
 * clearly intended to perform -- the same shape already used correctly by
 * {@code ReportConfigServiceImpl.loadSpec}'s history fallback -- since the broken field path has
 * no representable equivalent in a relational schema anyway.
 */
public interface ReportSpecHistoryRepository {

    ReportSpecHistory save(ReportSpecHistory history);

    Optional<ReportSpecHistory> findByReportCodeAndVersion(String reportCode, Integer version);

    Optional<ReportSpecHistory> findByReportCodeAndProductNameAndVersion(String reportCode, String productName,
            Integer version);
}
