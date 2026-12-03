package com.railcab.franchise.application;

import java.util.List;

import com.railcab.franchise.domain.eventtype.EventType;

/** Administration of the event type catalog for the session's organization. */
public interface EventTypeUseCase {

    /**
     * What to create or change. On a change {@code code} and {@code applicationCode} are ignored when blank and must match when
     * given; {@code version} is the version last read (of the shared row when the organization has no row of its own yet).
     */
    record Command(String code, String applicationCode, String description, Boolean locationBased, Boolean active, Long version) {
    }

    /** One event type as the organization sees it; {@code shared} when it is the shared row (no row of the organization's own). */
    record View(EventType eventType, boolean shared) {
    }

    /** The catalog in force for the organization, optionally only one application's and only the active ones. */
    List<View> list(String tenantId, String applicationCode, boolean activeOnly);

    /** Adds an event type of the organization's own; 409 when the code exists (shared or own). */
    View create(String tenantId, String actorUserId, Command command);

    /**
     * Changes the description, the place flag or the state of an event type for the organization. A shared code is not changed for
     * everyone: the organization gets its own row overriding it. 404 for an unknown code, 409 when the version is stale.
     */
    View update(String tenantId, String actorUserId, String code, Command command);
}
