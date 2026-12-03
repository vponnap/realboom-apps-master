package com.railcab.reports.setup.systemconfig.repository;

import java.util.Optional;

import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;

public interface SystemConfigHistoryRepository {

    SystemConfigHistory save(SystemConfigHistory history);

    Optional<SystemConfigHistory> findByProductNameAndVersion(String productName, Integer version);
}
