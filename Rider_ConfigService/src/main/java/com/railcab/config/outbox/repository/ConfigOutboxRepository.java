package com.railcab.config.outbox.repository;

import java.util.List;

import com.railcab.config.outbox.persistence.ConfigOutbox;

/** Persistence port for {@link ConfigOutbox}. */
public interface ConfigOutboxRepository {

    ConfigOutbox save(ConfigOutbox event);

    /** The oldest unpublished events, in id order. */
    List<ConfigOutbox> findUnpublished(int limit);

    /** Number of events not yet published. */
    long countUnpublished();
}
