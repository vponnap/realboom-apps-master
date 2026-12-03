package com.railcab.franchise.domain.eventtype;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Port of the event type catalog. Rows of an organization are only ever read or written with that organization's id. */
public interface EventTypeStore {

    /** The organization's own rows; only default also sees legacy unowned rows, unmerged. */
    List<EventType> visibleTo(String tenantId);

    /** The shared rows only. */
    List<EventType> shared();

    /** The organization's own row for a code. */
    Optional<EventType> findOwn(String tenantId, String code);

    /** The shared row for a code. */
    Optional<EventType> findShared(String code);

    /** Stores a new organization row; false when the organization already has that code. */
    boolean insert(EventType eventType, String actorUserId, Instant at);

    /** Replaces an organization row when its version is still {@code expectedVersion}; false otherwise. Bumps the version. */
    boolean update(EventType eventType, long expectedVersion, String actorUserId, Instant at);
}
