package com.railcab.reports.setup.templateconfig.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigPersistenceConstants;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class TemplateConfigMongoRepositoryAdapter implements TemplateConfigRepository {

    private final ReportsMongoTemplate<TemplateConfig> mongoTemplate;

    public TemplateConfigMongoRepositoryAdapter(ReportsMongoTemplate<TemplateConfig> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public TemplateConfig create(TemplateConfig template) {
        return mongoTemplate.createRecord(template);
    }

    @Override
    public TemplateConfig update(TemplateConfig template) {
        return mongoTemplate.update(template);
    }

    @Override
    public TemplateConfig updateWithSync(TemplateConfig template) {
        return mongoTemplate.updateRecord(template, TemplateConfig.class);
    }

    @Override
    public Optional<TemplateConfig> findById(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_ID).is(id);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(TemplateConfig.class, criteria));
    }

    @Override
    public Optional<TemplateConfig> findByIdNotDeleted(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.ID).is(id).and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(TemplateConfig.class, criteria));
    }

    @Override
    public List<TemplateConfig> findAllNotDeleted() {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_IS_DELETED).is(false);
        return mongoTemplate.findAllWithCriteria(TemplateConfig.class, criteria);
    }

    @Override
    public Optional<TemplateConfig> findByProductNameTemplateNameReportFormatNotDeleted(String productName,
            String templateName, ReportFormatEnum reportFormat) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_TEMPLATE_NAME).is(templateName)
                .and(ReportsConstants.FIELD_REPORT_FORMAT).is(reportFormat)
                .and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(TemplateConfig.class, criteria));
    }

    @Override
    public Optional<TemplateConfig> findByProductNameAndReportFormatNotDeleted(String productName, ReportFormatEnum reportFormat) {
        // Only STYLE templates are a product's default template for a format; "ne HTML" also matches documents stored
        // before the kind existed (no templateKind field).
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_REPORT_FORMAT).is(reportFormat)
                .and(TemplateConfigPersistenceConstants.FIELD_TEMPLATE_KIND).ne(TemplateKind.HTML.name())
                .and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(TemplateConfig.class, criteria));
    }

    @Override
    public List<TemplateConfig> findByProductNameActiveNotDeleted(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)
                .and(ReportsConstants.FIELD_IS_DELETED).is(false)
                .and(ReportsConstants.FIELD_ACTIVE).is(true);
        return mongoTemplate.findAllWithCriteria(TemplateConfig.class, criteria);
    }

    @Override
    public Optional<TemplateConfig> findByTemplateCode(String templateCode) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_TEMPLATE_CODE).is(templateCode);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(TemplateConfig.class, criteria));
    }

    @Override
    public Optional<TemplateConfig> findByTemplateCodeNotDeleted(String templateCode) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_TEMPLATE_CODE).is(templateCode)
                .and(ReportsConstants.FIELD_IS_DELETED).is(false);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(TemplateConfig.class, criteria));
    }
}
