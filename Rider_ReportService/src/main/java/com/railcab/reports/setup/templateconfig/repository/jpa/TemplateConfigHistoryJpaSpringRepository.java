package com.railcab.reports.setup.templateconfig.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.templateconfig.persistence.jpa.TemplateConfigHistoryEntity;

public interface TemplateConfigHistoryJpaSpringRepository extends JpaRepository<TemplateConfigHistoryEntity, String> {

    Optional<TemplateConfigHistoryEntity> findByTemplateIdAndVersion(String templateId, Integer version);
}
