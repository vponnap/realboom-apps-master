package com.railcab.config.catalog;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.setting.ConfigValueValidator;

/**
 * Upserts {@code config_definition} from the catalog file at startup. The catalog is the single source of truth:
 * every entry is inserted or brought up to date (and re-activated unless the entry says {@code "active": false}),
 * and a definition whose key is no longer in the file is marked inactive, never deleted (its stored values and history stay). Admins cannot edit
 * definitions at runtime. Safe to run on several instances at once (a lost insert race is retried once).
 */
@Component
public class ConfigCatalogLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ConfigCatalogLoader.class);

    private final ResourceLoader resourceLoader;
    private final ConfigServiceProperties properties;
    private final CatalogParser parser;
    private final ConfigValueValidator validator;
    private final ConfigDefinitionRepository definitions;
    private final TransactionOperations tx;
    private final ConfigDefaultsSeeder seeder;

    public ConfigCatalogLoader(ResourceLoader resourceLoader, ConfigServiceProperties properties, CatalogParser parser,
                               ConfigValueValidator validator, ConfigDefinitionRepository definitions,
                               TransactionOperations tx, ConfigDefaultsSeeder seeder) {
        this.seeder = seeder;
        this.resourceLoader = resourceLoader;
        this.properties = properties;
        this.parser = parser;
        this.validator = validator;
        this.definitions = definitions;
        this.tx = tx;
    }

    @Override
    public void run(ApplicationArguments args) {
        load();
        if (properties.isSeedDefaultsOnStartup()) {
            seeder.seed();
        }
    }

    /** Reads the configured catalog file and upserts it. */
    public CatalogLoadResult load() {
        Resource resource = resourceLoader.getResource(properties.getCatalog().getLocation());
        List<CatalogEntry> entries;
        try (InputStream in = resource.getInputStream()) {
            entries = parser.parse(in);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read the config catalog at " + properties.getCatalog().getLocation(), e);
        }
        CatalogLoadResult result;
        try {
            result = tx.execute(status -> upsert(entries));
        } catch (DataIntegrityViolationException e) {
            log.info("config.catalog.retry reason=concurrent-insert");
            result = tx.execute(status -> upsert(entries));
        }
        log.info("config.catalog.loaded definitions={} inserted={} updated={} deactivated={}", entries.size(),
                result.inserted(), result.updated(), result.deactivated());
        return result;
    }

    private CatalogLoadResult upsert(List<CatalogEntry> entries) {
        Map<String, ConfigDefinition> existing = new HashMap<>();
        definitions.findAll().forEach(d -> existing.put(d.getSettingKey(), d));
        int inserted = 0;
        int updated = 0;
        Set<String> inCatalog = new HashSet<>();
        for (CatalogEntry e : entries) {
            inCatalog.add(e.key());
            ConfigDefinition target = existing.get(e.key());
            boolean isNew = target == null;
            if (isNew) {
                target = new ConfigDefinition();
                target.setSettingKey(e.key());
            }
            boolean changed = apply(e, target);
            if (isNew) {
                definitions.save(target);
                inserted++;
            } else if (changed) {
                definitions.save(target);
                updated++;
            }
        }
        int deactivated = 0;
        for (ConfigDefinition d : existing.values()) {
            if (!inCatalog.contains(d.getSettingKey()) && d.isActive()) {
                d.setActive(false);
                definitions.save(d);
                deactivated++;
            }
        }
        return new CatalogLoadResult(inserted, updated, deactivated);
    }

    /** Copies the catalog fields onto {@code target}; returns whether anything differed. */
    private boolean apply(CatalogEntry e, ConfigDefinition target) {
        ConfigDefinition wanted = parser.toDefinition(e);
        wanted.setDefaultValue(validator.validate(wanted, e.defaultValue()));
        boolean changed = false;
        changed |= differs(target.getValueType(), wanted.getValueType());
        changed |= differs(target.getDefaultValue(), wanted.getDefaultValue());
        changed |= differs(target.getMinValue(), wanted.getMinValue());
        changed |= differs(target.getMaxValue(), wanted.getMaxValue());
        changed |= differs(target.getEnumValues(), wanted.getEnumValues());
        changed |= differs(target.getUnit(), wanted.getUnit());
        changed |= differs(target.getCategory(), wanted.getCategory());
        changed |= differs(target.getDescription(), wanted.getDescription());
        changed |= differs(target.getRisk(), wanted.getRisk());
        changed |= target.isCityOverridable() != wanted.isCityOverridable();
        changed |= differs(target.getOwnerService(), wanted.getOwnerService());
        changed |= differs(target.getWave(), wanted.getWave());
        changed |= differs(target.getConsumerReadiness(), wanted.getConsumerReadiness());
        changed |= target.isSeedDefault() != wanted.isSeedDefault();
        changed |= target.isActive() != wanted.isActive();
        target.setValueType(wanted.getValueType());
        target.setDefaultValue(wanted.getDefaultValue());
        target.setMinValue(wanted.getMinValue());
        target.setMaxValue(wanted.getMaxValue());
        target.setEnumValues(wanted.getEnumValues());
        target.setUnit(wanted.getUnit());
        target.setCategory(wanted.getCategory());
        target.setDescription(wanted.getDescription());
        target.setRisk(wanted.getRisk());
        target.setCityOverridable(wanted.isCityOverridable());
        target.setOwnerService(wanted.getOwnerService());
        target.setWave(wanted.getWave());
        target.setConsumerReadiness(wanted.getConsumerReadiness());
        target.setSeedDefault(wanted.isSeedDefault());
        target.setActive(wanted.isActive());
        return changed;
    }

    private static boolean differs(Object a, Object b) {
        return a == null ? b != null : !a.equals(b);
    }
}
