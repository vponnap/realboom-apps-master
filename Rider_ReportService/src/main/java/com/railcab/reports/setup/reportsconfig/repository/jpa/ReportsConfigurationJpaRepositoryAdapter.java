package com.railcab.reports.setup.reportsconfig.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.persistence.jpa.ReportsConfigurationEntity;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class ReportsConfigurationJpaRepositoryAdapter implements ReportsConfigurationRepository {

    private final ReportsConfigurationJpaSpringRepository springRepository;

    public ReportsConfigurationJpaRepositoryAdapter(ReportsConfigurationJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ReportsConfiguration save(ReportsConfiguration config) {
        return toDomain(springRepository.save(toEntity(config)));
    }

    @Override
    public ReportsConfiguration update(ReportsConfiguration config) {
        return toDomain(springRepository.save(toEntity(config)));
    }

    @Override
    public Optional<ReportsConfiguration> findByIdNotDeleted(String id) {
        return springRepository.findByIdAndIsDeletedNot(id, true).map(this::toDomain);
    }

    @Override
    public Optional<ReportsConfiguration> findByProductName(String productName) {
        return springRepository.findByProductName(productName).stream().findFirst().map(this::toDomain);
    }

    @Override
    public Optional<ReportsConfiguration> findByReportCode(String reportCode) {
        return springRepository.findAll().stream()
                .filter(entity -> entity.getReportSpecifications() != null
                        && entity.getReportSpecifications().stream()
                                .anyMatch(spec -> spec != null && reportCode.equals(spec.getReportCode())))
                .findFirst()
                .map(this::toDomain);
    }

    @Override
    public Optional<ReportsConfiguration> findByProductNameAndOutputFileName(String productName, String outputFileName) {
        return springRepository.findByProductName(productName).stream()
                .filter(entity -> entity.getReportSpecifications() != null
                        && entity.getReportSpecifications().stream()
                                .anyMatch(spec -> spec != null && outputFileName.equals(spec.getOutputFileName())))
                .findFirst()
                .map(this::toDomain);
    }

    @Override
    public Optional<ReportsConfiguration> findByProductNameAndReportCode(String productName, String reportCode) {
        return springRepository.findByProductName(productName).stream()
                .filter(entity -> entity.getReportSpecifications() != null
                        && entity.getReportSpecifications().stream()
                                .anyMatch(spec -> spec != null && reportCode.equals(spec.getReportCode())))
                .findFirst()
                .map(this::toDomain);
    }

    @Override
    public Optional<ReportsConfiguration> findByProductNameActive(String productName) {
        return springRepository.findByProductNameAndIsDeleted(productName, false).map(this::toDomain);
    }

    @Override
    public List<ReportsConfiguration> findAllNotDeleted() {
        return springRepository.findByIsDeletedNot(true).stream().map(this::toDomain).toList();
    }

    @Override
    public List<ReportsConfiguration> findAll() {
        return springRepository.findAll().stream().map(this::toDomain).toList();
    }

    private ReportsConfiguration toDomain(ReportsConfigurationEntity entity) {
        ReportsConfiguration config = new ReportsConfiguration();
        config.setId(entity.getId());
        config.setProductName(entity.getProductName());
        config.setReportSpecifications(entity.getReportSpecifications());
        config.setCreatedBy(entity.getCreatedBy());
        config.setCreatedAt(entity.getCreatedAt());
        config.setUpdatedBy(entity.getUpdatedBy());
        config.setUpdatedAt(entity.getUpdatedAt());
        config.setVersion(entity.getVersion());
        config.setActive(entity.getActive());
        config.setDeprecated(entity.getDeprecated());
        config.setIsDeleted(entity.getIsDeleted());
        config.setDeletedAt(entity.getDeletedAt());
        config.setDeletedBy(entity.getDeletedBy());
        return config;
    }

    private ReportsConfigurationEntity toEntity(ReportsConfiguration config) {
        ReportsConfigurationEntity entity = new ReportsConfigurationEntity();
        entity.setId(config.getId());
        entity.setProductName(config.getProductName());
        entity.setReportSpecifications(config.getReportSpecifications());
        entity.setCreatedBy(config.getCreatedBy());
        entity.setCreatedAt(config.getCreatedAt());
        entity.setUpdatedBy(config.getUpdatedBy());
        entity.setUpdatedAt(config.getUpdatedAt());
        entity.setVersion(config.getVersion());
        entity.setActive(config.getActive());
        entity.setDeprecated(config.getDeprecated());
        entity.setIsDeleted(config.getIsDeleted());
        entity.setDeletedAt(config.getDeletedAt());
        entity.setDeletedBy(config.getDeletedBy());
        return entity;
    }
}
