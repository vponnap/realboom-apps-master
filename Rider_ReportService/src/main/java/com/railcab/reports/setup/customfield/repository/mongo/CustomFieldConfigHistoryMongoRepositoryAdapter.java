package com.railcab.reports.setup.customfield.repository.mongo;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.customfield.model.CustomFieldConfigHistory;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigHistoryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class CustomFieldConfigHistoryMongoRepositoryAdapter implements CustomFieldConfigHistoryRepository {

    private final ReportsMongoTemplate<CustomFieldConfigHistory> mongoTemplate;

    public CustomFieldConfigHistoryMongoRepositoryAdapter(ReportsMongoTemplate<CustomFieldConfigHistory> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public CustomFieldConfigHistory save(CustomFieldConfigHistory history) {
        return mongoTemplate.createRecord(history);
    }
}
