package com.railcab.reports.setup.customfield.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.persistence.jpa.CustomFieldConfigEntity;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class CustomFieldConfigJpaRepositoryAdapter implements CustomFieldConfigRepository {

    private final CustomFieldConfigJpaSpringRepository springRepository;

    public CustomFieldConfigJpaRepositoryAdapter(CustomFieldConfigJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public CustomFieldConfig save(CustomFieldConfig config) {
        return toDomain(springRepository.save(toEntity(config)));
    }

    @Override
    public CustomFieldConfig update(CustomFieldConfig config) {
        return toDomain(springRepository.save(toEntity(config)));
    }

    @Override
    public Optional<CustomFieldConfig> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<CustomFieldConfig> findByProductName(String productName) {
        return springRepository.findByProductName(productName).map(this::toDomain);
    }

    @Override
    public Optional<CustomFieldConfig> findByIdActiveLatest(String id) {
        return springRepository.findByIdAndIsLatestAndIsDeleted(id, true, false).map(this::toDomain);
    }

    @Override
    public Optional<CustomFieldConfig> findByProductNameActiveLatest(String productName) {
        return springRepository.findByProductNameAndIsLatestAndIsDeleted(productName, true, false).map(this::toDomain);
    }

    @Override
    public List<CustomFieldConfig> findAllActiveLatest() {
        return springRepository.findByIsDeletedAndIsLatest(false, true).stream().map(this::toDomain).toList();
    }

    private CustomFieldConfig toDomain(CustomFieldConfigEntity entity) {
        CustomFieldConfig config = entity.getPayload();
        config.setId(entity.getId());
        return config;
    }

    private CustomFieldConfigEntity toEntity(CustomFieldConfig config) {
        return CustomFieldConfigEntity.builder()
                .id(config.getId())
                .productName(config.getProductName())
                .isDeleted(config.getIsDeleted())
                .isLatest(config.getIsLatest())
                .payload(config)
                .build();
    }
}
