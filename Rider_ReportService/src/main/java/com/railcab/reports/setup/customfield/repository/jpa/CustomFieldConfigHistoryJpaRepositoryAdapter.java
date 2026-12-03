package com.railcab.reports.setup.customfield.repository.jpa;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.customfield.model.CustomFieldConfigHistory;
import com.railcab.reports.setup.customfield.persistence.jpa.CustomFieldConfigHistoryEntity;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigHistoryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class CustomFieldConfigHistoryJpaRepositoryAdapter implements CustomFieldConfigHistoryRepository {

    private final CustomFieldConfigHistoryJpaSpringRepository springRepository;

    public CustomFieldConfigHistoryJpaRepositoryAdapter(CustomFieldConfigHistoryJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public CustomFieldConfigHistory save(CustomFieldConfigHistory history) {
        CustomFieldConfigHistoryEntity entity = new CustomFieldConfigHistoryEntity();
        entity.setId(history.getId());
        entity.setParentConfigId(history.getParentConfigId());
        entity.setProductName(history.getProductName());
        entity.setVersion(history.getVersion());
        entity.setCreatedAt(history.getCreatedAt());
        entity.setArchivedAt(history.getArchivedAt());
        entity.setArchivedBy(history.getArchivedBy());
        entity.setSnapshotJson(history.getSnapshotJson());
        CustomFieldConfigHistoryEntity saved = springRepository.save(entity);

        CustomFieldConfigHistory result = new CustomFieldConfigHistory();
        result.setId(saved.getId());
        result.setParentConfigId(saved.getParentConfigId());
        result.setProductName(saved.getProductName());
        result.setVersion(saved.getVersion());
        result.setCreatedAt(saved.getCreatedAt());
        result.setArchivedAt(saved.getArchivedAt());
        result.setArchivedBy(saved.getArchivedBy());
        result.setSnapshotJson(saved.getSnapshotJson());
        return result;
    }
}
