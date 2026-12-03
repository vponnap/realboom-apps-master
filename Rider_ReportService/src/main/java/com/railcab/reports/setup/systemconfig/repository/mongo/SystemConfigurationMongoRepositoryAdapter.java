package com.railcab.reports.setup.systemconfig.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class SystemConfigurationMongoRepositoryAdapter implements SystemConfigurationRepository {

    private final ReportsMongoTemplate<SystemConfiguration> mongoTemplate;

    public SystemConfigurationMongoRepositoryAdapter(ReportsMongoTemplate<SystemConfiguration> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public SystemConfiguration save(SystemConfiguration config) {
        return mongoTemplate.createRecord(config);
    }

    @Override
    public SystemConfiguration update(SystemConfiguration config) {
        return mongoTemplate.updateRecord(config, SystemConfiguration.class);
    }

    @Override
    public Optional<SystemConfiguration> findByProductName(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(SystemConfiguration.class, criteria));
    }

    @Override
    public Optional<SystemConfiguration> findById(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.ID).is(id);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(SystemConfiguration.class, criteria));
    }

    @Override
    public Optional<SystemConfiguration> findByIdNotDeleted(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.ID).is(id).and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(SystemConfiguration.class, criteria));
    }

    @Override
    public Optional<SystemConfiguration> findByProductNameNotDeleted(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(SystemConfiguration.class, criteria));
    }

    @Override
    public List<SystemConfiguration> findAllNotDeleted() {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_IS_DELETED).is(false);
        return mongoTemplate.findAllWithCriteria(SystemConfiguration.class, criteria);
    }

    @Override
    public List<SystemConfiguration> findAllByProductNameNotDeleted(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_IS_DELETED).ne(true);
        return mongoTemplate.findAllWithCriteria(SystemConfiguration.class, criteria);
    }

    @Override
    public Optional<SystemConfiguration> findByMerchantConfigEndpointActiveNotDeleted(String endpoint) {
        Criteria criteria = Criteria.where("merchantConfigEndpoint").is(endpoint)
                .and(ReportsConstants.FIELD_IS_DELETED).is(false)
                .and(ReportsConstants.FIELD_ACTIVE).is(true);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(SystemConfiguration.class, criteria));
    }

    @Override
    public List<SystemConfiguration> findAll() {
        return mongoTemplate.findAllRecords(SystemConfiguration.class);
    }
}
