package com.matrimonial.api.repository;

import com.matrimonial.api.domain.OperationalSettings;

import java.util.Optional;

public interface OperationalSettingsRepository {
    OperationalSettings save(OperationalSettings settings);

    Optional<OperationalSettings> findById(String id);
}
