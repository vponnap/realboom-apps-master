package com.railcab.reports.setup.templateconfig.repository;

import java.util.Optional;

import com.railcab.reports.setup.templateconfig.model.TemplateConfigHistory;

public interface TemplateConfigHistoryRepository {

    TemplateConfigHistory save(TemplateConfigHistory history);

    Optional<TemplateConfigHistory> findByTemplateIdAndVersion(String templateId, Integer version);
}
