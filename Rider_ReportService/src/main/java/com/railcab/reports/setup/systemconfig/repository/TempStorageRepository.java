package com.railcab.reports.setup.systemconfig.repository;

import java.util.Optional;

import com.railcab.reports.setup.systemconfig.model.TempStorage;

public interface TempStorageRepository {

    TempStorage save(TempStorage tempStorage);

    Optional<TempStorage> findById(String id);
}
