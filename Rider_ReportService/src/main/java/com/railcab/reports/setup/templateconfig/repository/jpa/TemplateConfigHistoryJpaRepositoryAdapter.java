package com.railcab.reports.setup.templateconfig.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.templateconfig.model.TemplateConfigHistory;
import com.railcab.reports.setup.templateconfig.persistence.jpa.TemplateConfigHistoryEntity;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigHistoryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class TemplateConfigHistoryJpaRepositoryAdapter implements TemplateConfigHistoryRepository {

    private final TemplateConfigHistoryJpaSpringRepository springRepository;

    public TemplateConfigHistoryJpaRepositoryAdapter(TemplateConfigHistoryJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public TemplateConfigHistory save(TemplateConfigHistory history) {
        return toDomain(springRepository.save(toEntity(history)));
    }

    @Override
    public Optional<TemplateConfigHistory> findByTemplateIdAndVersion(String templateId, Integer version) {
        return springRepository.findByTemplateIdAndVersion(templateId, version).map(this::toDomain);
    }

    private TemplateConfigHistory toDomain(TemplateConfigHistoryEntity entity) {
        TemplateConfigHistory history = new TemplateConfigHistory();
        history.setTemplateId(entity.getTemplateId());
        history.setTemplateName(entity.getTemplateName());
        history.setVersion(entity.getVersion());
        history.setSnapshotJson(entity.getSnapshotJson());
        history.setChangedBy(entity.getChangedBy());
        history.setChangedAt(entity.getChangedAt());
        history.setChangeReason(entity.getChangeReason());
        return history;
    }

    private TemplateConfigHistoryEntity toEntity(TemplateConfigHistory history) {
        TemplateConfigHistoryEntity entity = new TemplateConfigHistoryEntity();
        entity.setTemplateId(history.getTemplateId());
        entity.setTemplateName(history.getTemplateName());
        entity.setVersion(history.getVersion());
        entity.setSnapshotJson(history.getSnapshotJson());
        entity.setChangedBy(history.getChangedBy());
        entity.setChangedAt(history.getChangedAt());
        entity.setChangeReason(history.getChangeReason());
        return entity;
    }
}
