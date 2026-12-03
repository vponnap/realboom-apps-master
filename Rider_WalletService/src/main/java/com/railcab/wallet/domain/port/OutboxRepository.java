package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.OutboxEvent;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Transactional outbox: events written with the change they describe, relayed afterwards. */
public interface OutboxRepository {

    /**
     * A pending event and how often its delivery failed so far.
     *
     * @param event    the event
     * @param attempts failed attempts
     */
    record Pending(OutboxEvent event, int attempts) {
    }

    /** Appends an event in the caller's transaction. */
    void append(OutboxEvent event);

    /** @return up to {@code limit} PENDING events, oldest first */
    List<Pending> fetchPending(int limit);

    void markSent(UUID id, Instant sentAt);

    /**
     * Records a failed delivery.
     *
     * @param id       event id
     * @param attempts failed attempts including this one
     * @param error    short reason (no secrets)
     * @param giveUp   true to stop retrying (status FAILED)
     */
    void markFailed(UUID id, int attempts, String error, boolean giveUp);
}
