package com.railcab.reports.setup.systemconfig.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigHistoryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class SystemConfigHistoryMongoRepositoryAdapter implements SystemConfigHistoryRepository {

    private final ReportsMongoTemplate<SystemConfigHistory> mongoTemplate;

    public SystemConfigHistoryMongoRepositoryAdapter(ReportsMongoTemplate<SystemConfigHistory> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public SystemConfigHistory save(SystemConfigHistory history) {
        return mongoTemplate.createRecord(history);
    }

    @Override
    public Optional<SystemConfigHistory> findByProductNameAndVersion(String productName, Integer version) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_VERSION).is(version);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(SystemConfigHistory.class, criteria));
    }
}
