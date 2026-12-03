package com.railcab.reports.setup.customfield.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class CustomFieldConfigMongoRepositoryAdapter implements CustomFieldConfigRepository {

    private final ReportsMongoTemplate<CustomFieldConfig> mongoTemplate;

    public CustomFieldConfigMongoRepositoryAdapter(ReportsMongoTemplate<CustomFieldConfig> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public CustomFieldConfig save(CustomFieldConfig config) {
        return mongoTemplate.create(config);
    }

    @Override
    public CustomFieldConfig update(CustomFieldConfig config) {
        return mongoTemplate.update(config);
    }

    @Override
    public Optional<CustomFieldConfig> findById(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.ID).is(id);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(CustomFieldConfig.class, criteria));
    }

    @Override
    public Optional<CustomFieldConfig> findByProductName(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(CustomFieldConfig.class, criteria));
    }

    @Override
    public Optional<CustomFieldConfig> findByIdActiveLatest(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.ID).is(id)
                .and(ReportsConstants.FIELD_IS_LATEST).is(true)
                .and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(CustomFieldConfig.class, criteria));
    }

    @Override
    public Optional<CustomFieldConfig> findByProductNameActiveLatest(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_IS_LATEST).is(true)
                .and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(CustomFieldConfig.class, criteria));
    }

    @Override
    public List<CustomFieldConfig> findAllActiveLatest() {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_IS_DELETED).is(false)
                .and(ReportsConstants.FIELD_IS_LATEST).is(true);
        return mongoTemplate.findAllWithCriteria(CustomFieldConfig.class, criteria);
    }
}
