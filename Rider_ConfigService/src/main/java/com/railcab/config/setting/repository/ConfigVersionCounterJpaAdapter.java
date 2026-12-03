package com.railcab.config.setting.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.setting.persistence.ConfigVersionCounter;

/**
 * JPA implementation of {@link ConfigVersionCounterRepository}. The increment is a single {@code UPDATE}, which
 * takes the row lock and holds it to the end of the caller's transaction (so concurrent changes queue up and each
 * gets its own version); the value is then read back inside the same transaction. The row is normally created by
 * migration V1; when it is missing (schemas generated from the entities, e.g. H2 tests) it is created on first use.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigVersionCounterJpaAdapter implements ConfigVersionCounterRepository {

    private final ConfigVersionCounterJpaRepository jpa;

    public ConfigVersionCounterJpaAdapter(ConfigVersionCounterJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long next() {
        if (jpa.increment(java.time.Instant.now()) == 0) {
            ensureRow();
            jpa.increment(java.time.Instant.now());
        }
        return jpa.currentVersion();
    }

    @Override
    public long current() {
        Long value = jpa.currentVersion();
        return value == null ? 0 : value;
    }

    private void ensureRow() {
        try {
            ConfigVersionCounter row = new ConfigVersionCounter();
            row.setCurrentVersion(0);
            jpa.saveAndFlush(row);
        } catch (DataIntegrityViolationException e) {
            // another transaction created it first
        }
    }
}
