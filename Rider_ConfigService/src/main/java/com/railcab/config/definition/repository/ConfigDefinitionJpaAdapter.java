package com.railcab.config.definition.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.config.definition.persistence.ConfigDefinition;

/** JPA implementation of {@link ConfigDefinitionRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigDefinitionJpaAdapter implements ConfigDefinitionRepository {

    private final ConfigDefinitionJpaRepository jpa;

    public ConfigDefinitionJpaAdapter(ConfigDefinitionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ConfigDefinition save(ConfigDefinition definition) {
        return jpa.saveAndFlush(definition);
    }

    @Override
    public Optional<ConfigDefinition> findByKey(String settingKey) {
        return jpa.findBySettingKey(settingKey);
    }

    @Override
    public List<ConfigDefinition> findAll() {
        return jpa.findAllByOrderBySettingKeyAsc();
    }

    @Override
    public List<ConfigDefinition> findAllActive() {
        return jpa.findAllByActiveTrueOrderBySettingKeyAsc();
    }

    @Override
    public List<ConfigDefinition> findByKeys(Collection<String> keys) {
        return keys.isEmpty() ? List.of() : jpa.findBySettingKeyIn(keys);
    }
}
