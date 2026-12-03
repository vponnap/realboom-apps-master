package com.railcab.reports.setup.templateconfig.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.setup.templateconfig.persistence.jpa.TemplateConfigEntity;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class TemplateConfigJpaRepositoryAdapter implements TemplateConfigRepository {

    private final TemplateConfigJpaSpringRepository springRepository;

    public TemplateConfigJpaRepositoryAdapter(TemplateConfigJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public TemplateConfig create(TemplateConfig template) {
        return toDomain(springRepository.save(toEntity(template)));
    }

    @Override
    public TemplateConfig update(TemplateConfig template) {
        return toDomain(springRepository.save(toEntity(template)));
    }

    @Override
    public TemplateConfig updateWithSync(TemplateConfig template) {
        return toDomain(springRepository.save(toEntity(template)));
    }

    @Override
    public Optional<TemplateConfig> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<TemplateConfig> findByIdNotDeleted(String id) {
        return springRepository.findByIdAndIsDeleted(id, false).map(this::toDomain);
    }

    @Override
    public List<TemplateConfig> findAllNotDeleted() {
        return springRepository.findByIsDeleted(false).stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<TemplateConfig> findByProductNameTemplateNameReportFormatNotDeleted(String productName,
            String templateName, ReportFormatEnum reportFormat) {
        return springRepository.findByProductNameAndTemplateNameAndReportFormatAndIsDeleted(productName, templateName,
                reportFormat, false).map(this::toDomain);
    }

    @Override
    public Optional<TemplateConfig> findByProductNameAndReportFormatNotDeleted(String productName, ReportFormatEnum reportFormat) {
        // Only STYLE templates are a product's default template for a format (see TemplateConfigRepository).
        return springRepository.findByProductNameAndReportFormatAndTemplateKindAndIsDeleted(productName, reportFormat,
                        TemplateKind.STYLE, false)
                .map(this::toDomain);
    }

    @Override
    public List<TemplateConfig> findByProductNameActiveNotDeleted(String productName) {
        return springRepository.findByProductNameAndIsDeletedAndActive(productName, false, true).stream()
                .map(this::toDomain).toList();
    }

    @Override
    public Optional<TemplateConfig> findByTemplateCode(String templateCode) {
        return springRepository.findByTemplateCode(templateCode).map(this::toDomain);
    }

    @Override
    public Optional<TemplateConfig> findByTemplateCodeNotDeleted(String templateCode) {
        return springRepository.findByTemplateCodeAndIsDeleted(templateCode, false).map(this::toDomain);
    }

    private TemplateConfig toDomain(TemplateConfigEntity entity) {
        TemplateConfig config = entity.getPayload();
        config.setId(entity.getId());
        return config;
    }

    private TemplateConfigEntity toEntity(TemplateConfig config) {
        return TemplateConfigEntity.builder()
                .id(config.getId())
                .productName(config.getProductName())
                .templateName(config.getTemplateName())
                .reportFormat(config.getReportFormat())
                .templateCode(config.getTemplateCode())
                .isDeleted(config.getIsDeleted())
                .active(config.getActive())
                .templateKind(config.getTemplateKind())
                .payload(config)
                .build();
    }
}
