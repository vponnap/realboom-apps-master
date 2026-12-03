package com.railcab.config.catalog;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.outbox.ConfigOutboxService;
import com.railcab.config.setting.model.ChangeAction;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.model.ValueStatus;
import com.railcab.config.setting.persistence.ConfigValue;
import com.railcab.config.setting.persistence.ConfigValueHistory;
import com.railcab.config.setting.repository.ConfigValueHistoryRepository;
import com.railcab.config.setting.repository.ConfigValueRepository;
import com.railcab.config.setting.repository.ConfigVersionCounterRepository;

/**
 * First-run seeding: stores the catalog default as the GLOBAL value of every ACTIVE definition that has no GLOBAL
 * row yet, with a fresh version, {@code set_by=system}, reason "initial default" and a history row of action SEED
 * (maker "system", no checker). Strictly insert-if-absent: an existing row is never touched, so admin changes
 * survive restarts, a key added to the catalog later is seeded on the next start, and inactive definitions keep
 * their stored values. City rows are never seeded. Definitions with {@code seed=false} are skipped. No change
 * request is created; an outbox event is written for each seeded key like for any change.
 *
 * <p>Safe when two instances start together: each key is handled inside a transaction that first takes the
 * global counter lock and re-checks for the row; the unique (key, scope) constraint is the backstop and a
 * duplicate-key race is ignored.
 */
@Component
public class ConfigDefaultsSeeder {
    private static final Logger log = LoggerFactory.getLogger(ConfigDefaultsSeeder.class);

    private final ConfigDefinitionRepository definitions;
    private final ConfigValueRepository values;
    private final ConfigValueHistoryRepository history;
    private final ConfigVersionCounterRepository counter;
    private final ConfigOutboxService outbox;
    private final TransactionOperations tx;
    private final Clock clock;

    public ConfigDefaultsSeeder(ConfigDefinitionRepository definitions, ConfigValueRepository values,
                                ConfigValueHistoryRepository history, ConfigVersionCounterRepository counter,
                                ConfigOutboxService outbox, TransactionOperations tx, Clock clock) {
        this.definitions = definitions;
        this.values = values;
        this.history = history;
        this.counter = counter;
        this.outbox = outbox;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * Seeds every missing default.
     *
     * @return how many values were inserted
     */
    public int seed() {
        Set<String> haveGlobal = new HashSet<>();
        values.findGlobal().forEach(v -> haveGlobal.add(v.getSettingKey()));
        List<ConfigDefinition> todo = definitions.findAllActive().stream()
                .filter(ConfigDefinition::isSeedDefault)
                .filter(d -> d.getDefaultValue() != null)
                .filter(d -> !haveGlobal.contains(d.getSettingKey()))
                .toList();
        int seeded = 0;
        for (int from = 0; from < todo.size(); from += CatalogConstants.SEED_BATCH) {
            List<ConfigDefinition> batch = todo.subList(from, Math.min(from + CatalogConstants.SEED_BATCH, todo.size()));
            try {
                Integer n = tx.execute(status -> insertAll(batch));
                seeded += n == null ? 0 : n;
            } catch (DataIntegrityViolationException e) {
                // Another instance won a race inside this batch: redo it key by key and ignore the duplicates.
                for (ConfigDefinition d : batch) {
                    try {
                        Integer n = tx.execute(status -> insertAll(List.of(d)));
                        seeded += n == null ? 0 : n;
                    } catch (DataIntegrityViolationException ignored) {
                        log.debug("config.seed.skipped key={} reason=already-seeded", d.getSettingKey());
                    }
                }
            }
        }
        log.info("config.seed.done seeded={} candidates={}", seeded, todo.size());
        return seeded;
    }

    private int insertAll(List<ConfigDefinition> batch) {
        int inserted = 0;
        for (ConfigDefinition d : batch) {
            long version = counter.next(); // global lock first, then re-check for a row another instance just made
            if (values.find(d.getSettingKey(), ScopeType.GLOBAL, "").isPresent()) {
                continue;
            }
            Instant now = clock.instant();
            ConfigValue row = new ConfigValue();
            row.setSettingKey(d.getSettingKey());
            row.setScopeType(ScopeType.GLOBAL);
            row.setScopeId("");
            row.setValue(d.getDefaultValue());
            row.setStatus(ValueStatus.ACTIVE);
            row.setVersion(version);
            row.setEffectiveFrom(now);
            row.setSetBy(CatalogConstants.SYSTEM);
            row.setReason(CatalogConstants.REASON);
            values.save(row);
            ConfigValueHistory h = new ConfigValueHistory();
            h.setSettingKey(d.getSettingKey());
            h.setScopeType(ScopeType.GLOBAL);
            h.setScopeId("");
            h.setVersion(version);
            h.setOldValue(null);
            h.setNewValue(d.getDefaultValue());
            h.setAction(ChangeAction.SEED);
            h.setReason(CatalogConstants.REASON);
            h.setMaker(CatalogConstants.SYSTEM);
            h.setEffectiveFrom(now);
            h.setCreatedAt(now);
            history.save(h);
            outbox.recordChange(version, List.of(d.getSettingKey()), ScopeType.GLOBAL, "");
            inserted++;
        }
        return inserted;
    }
}
