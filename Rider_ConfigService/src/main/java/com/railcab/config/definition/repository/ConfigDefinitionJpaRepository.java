package com.railcab.config.definition.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.config.definition.persistence.ConfigDefinition;

/** Spring Data repository behind {@link ConfigDefinitionJpaAdapter}. */
public interface ConfigDefinitionJpaRepository extends JpaRepository<ConfigDefinition, Long> {

    Optional<ConfigDefinition> findBySettingKey(String settingKey);

    List<ConfigDefinition> findAllByOrderBySettingKeyAsc();

    List<ConfigDefinition> findAllByActiveTrueOrderBySettingKeyAsc();

    List<ConfigDefinition> findBySettingKeyIn(Collection<String> keys);
}
