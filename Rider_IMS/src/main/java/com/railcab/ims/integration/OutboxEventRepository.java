package com.railcab.ims.integration;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Store-agnostic, append-only port. */
public interface OutboxEventRepository {
    OutboxEvent append(OutboxEvent event);

    Page<OutboxEvent> findByOccurredAtAfterOrderByOccurredAtAsc(Instant since, Pageable pageable);

    long countByOccurredAtAfter(Instant since);

    /** For §11.1 NFR-006-style health reporting: the oldest event, if any (proxy for outbox lag). */
    List<OutboxEvent> findOldest(int limit);
}
