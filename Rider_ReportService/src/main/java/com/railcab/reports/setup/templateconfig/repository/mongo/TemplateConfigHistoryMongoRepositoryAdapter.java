package com.railcab.reports.setup.templateconfig.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.templateconfig.model.TemplateConfigHistory;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigHistoryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class TemplateConfigHistoryMongoRepositoryAdapter implements TemplateConfigHistoryRepository {

    private final ReportsMongoTemplate<TemplateConfigHistory> mongoTemplate;

    public TemplateConfigHistoryMongoRepositoryAdapter(ReportsMongoTemplate<TemplateConfigHistory> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public TemplateConfigHistory save(TemplateConfigHistory history) {
        return mongoTemplate.createRecord(history);
    }

    @Override
    public Optional<TemplateConfigHistory> findByTemplateIdAndVersion(String templateId, Integer version) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_TEMPLATE_ID).is(templateId)
                .and(ReportsConstants.FIELD_VERSION).is(version);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(TemplateConfigHistory.class, criteria));
    }
}
