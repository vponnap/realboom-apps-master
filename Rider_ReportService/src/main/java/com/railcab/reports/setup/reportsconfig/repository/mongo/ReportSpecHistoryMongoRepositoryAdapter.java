package com.railcab.reports.setup.reportsconfig.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.repository.ReportSpecHistoryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class ReportSpecHistoryMongoRepositoryAdapter implements ReportSpecHistoryRepository {

    private final ReportsMongoTemplate<ReportSpecHistory> mongoTemplate;

    public ReportSpecHistoryMongoRepositoryAdapter(ReportsMongoTemplate<ReportSpecHistory> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public ReportSpecHistory save(ReportSpecHistory history) {
        return mongoTemplate.createRecord(history);
    }

    @Override
    public Optional<ReportSpecHistory> findByReportCodeAndVersion(String reportCode, Integer version) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_REPORT_CODE_SIMPLE).is(reportCode)
                .and(ReportsConstants.FIELD_VERSION).is(version);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(ReportSpecHistory.class, criteria));
    }

    @Override
    public Optional<ReportSpecHistory> findByReportCodeAndProductNameAndVersion(String reportCode, String productName,
            Integer version) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_REPORT_CODE_SIMPLE).is(reportCode)
                .and(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_VERSION).is(version);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(ReportSpecHistory.class, criteria));
    }
}
