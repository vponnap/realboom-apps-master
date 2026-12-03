package com.railcab.config.definition.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.config.definition.persistence.ConfigDefinition;

/** Persistence port for {@link ConfigDefinition}. */
public interface ConfigDefinitionRepository {

    /** Inserts or updates a definition; a duplicate key raises a data-integrity violation. */
    ConfigDefinition save(ConfigDefinition definition);

    /** Finds a definition (active or not) by its key. */
    Optional<ConfigDefinition> findByKey(String settingKey);

    /** All definitions, active and inactive, ordered by key. */
    List<ConfigDefinition> findAll();

    /** Active definitions ordered by key. */
    List<ConfigDefinition> findAllActive();

    /** Definitions whose key is in {@code keys}, active or not. */
    List<ConfigDefinition> findByKeys(java.util.Collection<String> keys);
}
