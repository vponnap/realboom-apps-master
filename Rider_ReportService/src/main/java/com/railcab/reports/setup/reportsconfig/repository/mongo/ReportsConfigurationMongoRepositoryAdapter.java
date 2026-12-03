package com.railcab.reports.setup.reportsconfig.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;

/**
 * Default adapter -- delegates to the existing {@link ReportsMongoTemplate}, so
 * Redis/search-sync-on-write behavior already inside its createRecord/updateRecord is
 * preserved unchanged.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class ReportsConfigurationMongoRepositoryAdapter implements ReportsConfigurationRepository {

    private final ReportsMongoTemplate<ReportsConfiguration> mongoTemplate;

    public ReportsConfigurationMongoRepositoryAdapter(ReportsMongoTemplate<ReportsConfiguration> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public ReportsConfiguration save(ReportsConfiguration config) {
        return mongoTemplate.createRecord(config);
    }

    @Override
    public ReportsConfiguration update(ReportsConfiguration config) {
        return mongoTemplate.updateRecord(config, ReportsConfiguration.class);
    }

    @Override
    public Optional<ReportsConfiguration> findByIdNotDeleted(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.ID).is(id)
                .and(ReportsConstants.FIELD_IS_DELETED).ne(true);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(ReportsConfiguration.class, criteria));
    }

    @Override
    public Optional<ReportsConfiguration> findByProductName(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(ReportsConfiguration.class, criteria));
    }

    @Override
    public Optional<ReportsConfiguration> findByProductNameAndReportCode(String productName, String reportCode) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_REPORT_CODE).is(reportCode);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(ReportsConfiguration.class, criteria));
    }

    @Override
    public Optional<ReportsConfiguration> findByReportCode(String reportCode) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_REPORT_SPEC_CODE).is(reportCode);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(ReportsConfiguration.class, criteria));
    }

    @Override
    public Optional<ReportsConfiguration> findByProductNameAndOutputFileName(String productName, String outputFileName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_REPORT_SPEC_OUTPUT_FILE_NAME).is(outputFileName);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(ReportsConfiguration.class, criteria));
    }

    @Override
    public Optional<ReportsConfiguration> findByProductNameActive(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(ReportsConfiguration.class, criteria));
    }

    @Override
    public List<ReportsConfiguration> findAllNotDeleted() {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_IS_DELETED).ne(true);
        return mongoTemplate.findAllWithCriteria(ReportsConfiguration.class, criteria);
    }

    @Override
    public List<ReportsConfiguration> findAll() {
        return mongoTemplate.findAllRecords(ReportsConfiguration.class);
    }
}
