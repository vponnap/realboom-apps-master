package com.railcab.reports.setup.customfield.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.reports.setup.customfield.model.CustomFieldConfig;

/**
 * Store-agnostic port for {@link CustomFieldConfig} persistence. Implemented by
 * {@code CustomFieldConfigMongoRepositoryAdapter} (default) or
 * {@code CustomFieldConfigJpaRepositoryAdapter}, selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 */
public interface CustomFieldConfigRepository {

    CustomFieldConfig save(CustomFieldConfig config);

    CustomFieldConfig update(CustomFieldConfig config);

    Optional<CustomFieldConfig> findById(String id);

    Optional<CustomFieldConfig> findByProductName(String productName);

    Optional<CustomFieldConfig> findByIdActiveLatest(String id);

    Optional<CustomFieldConfig> findByProductNameActiveLatest(String productName);

    List<CustomFieldConfig> findAllActiveLatest();
}
