package com.railcab.reports.setup.systemconfig.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.systemconfig.model.TempStorage;
import com.railcab.reports.setup.systemconfig.repository.TempStorageRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class TempStorageMongoRepositoryAdapter implements TempStorageRepository {

    private final ReportsMongoTemplate<TempStorage> mongoTemplate;

    public TempStorageMongoRepositoryAdapter(ReportsMongoTemplate<TempStorage> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public TempStorage save(TempStorage tempStorage) {
        return mongoTemplate.createRecord(tempStorage);
    }

    @Override
    public Optional<TempStorage> findById(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_ID).is(id);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(TempStorage.class, criteria));
    }
}
