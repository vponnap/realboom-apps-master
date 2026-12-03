package com.railcab.config.outbox.repository;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.config.outbox.persistence.ConfigOutbox;
import com.railcab.config.persistence.PageRequests;

/** JPA implementation of {@link ConfigOutboxRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigOutboxJpaAdapter implements ConfigOutboxRepository {

    private final ConfigOutboxJpaRepository jpa;

    public ConfigOutboxJpaAdapter(ConfigOutboxJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ConfigOutbox save(ConfigOutbox event) {
        return jpa.saveAndFlush(event);
    }

    @Override
    public List<ConfigOutbox> findUnpublished(int limit) {
        return jpa.findByPublishedAtIsNullOrderByIdAsc(PageRequests.limit(limit));
    }

    @Override
    public long countUnpublished() {
        return jpa.countByPublishedAtIsNull();
    }
}
