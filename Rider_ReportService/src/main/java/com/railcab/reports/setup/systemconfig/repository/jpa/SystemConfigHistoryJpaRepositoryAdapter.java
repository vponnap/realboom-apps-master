package com.railcab.reports.setup.systemconfig.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;
import com.railcab.reports.setup.systemconfig.persistence.jpa.SystemConfigHistoryEntity;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigHistoryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class SystemConfigHistoryJpaRepositoryAdapter implements SystemConfigHistoryRepository {

    private final SystemConfigHistoryJpaSpringRepository springRepository;

    public SystemConfigHistoryJpaRepositoryAdapter(SystemConfigHistoryJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public SystemConfigHistory save(SystemConfigHistory history) {
        return toDomain(springRepository.save(toEntity(history)));
    }

    @Override
    public Optional<SystemConfigHistory> findByProductNameAndVersion(String productName, Integer version) {
        return springRepository.findByProductNameAndVersion(productName, version).map(this::toDomain);
    }

    private SystemConfigHistory toDomain(SystemConfigHistoryEntity entity) {
        SystemConfigHistory history = new SystemConfigHistory();
        history.setId(entity.getId());
        history.setProductName(entity.getProductName());
        history.setVersion(entity.getVersion());
        history.setSnapshotJson(entity.getSnapshotJson());
        history.setChangedAt(entity.getChangedAt());
        history.setChangeReason(entity.getChangeReason());
        return history;
    }

    private SystemConfigHistoryEntity toEntity(SystemConfigHistory history) {
        SystemConfigHistoryEntity entity = new SystemConfigHistoryEntity();
        entity.setId(history.getId());
        entity.setProductName(history.getProductName());
        entity.setVersion(history.getVersion());
        entity.setSnapshotJson(history.getSnapshotJson());
        entity.setChangedAt(history.getChangedAt());
        entity.setChangeReason(history.getChangeReason());
        return entity;
    }
}
