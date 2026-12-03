package com.railcab.franchise.application;

import com.railcab.franchise.domain.eventtype.EventType;

/**
 * The event type catalog as the rest of the service reads it (docs/FRANCHISE_PLAN.md, step 5 and the build contract). Other
 * features depend on this interface only, never on the catalog's store.
 */
public interface EventTypeCatalog {

    /**
     * True when the application has an active, location-based event type in the shared catalog: its sales are routed by place, so
     * a franchise for it needs a place.
     */
    boolean isLocationBased(String applicationCode);

    /**
     * True when the shared catalog has any row (active or not) for the application, so its {@link #isLocationBased(String)} answer is
     * the catalog's own word and not just "no rows".
     */
    default boolean hasApplication(String applicationCode) {
        return false;
    }

    /** As {@link #isLocationBased(String)}, as the organization sees the catalog (its own rows override the shared ones). */
    boolean isLocationBased(String tenantId, String applicationCode);

    /**
     * The event type for a code as the organization sees it, switched on or off.
     *
     * @throws com.railcab.franchise.domain.eventtype.UnknownEventTypeException when the catalog has no such code
     */
    EventType requireKnown(String tenantId, String code);

    /**
     * The event type for a code, which must be switched on for the organization (a new commission plan may only name one of those).
     *
     * @throws com.railcab.franchise.domain.eventtype.UnknownEventTypeException when the code is unknown or switched off
     */
    EventType requireActive(String tenantId, String code);
}
