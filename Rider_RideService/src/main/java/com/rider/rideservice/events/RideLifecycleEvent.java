package com.rider.rideservice.events;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Published (as a Spring {@code ApplicationEvent}, i.e. via {@code ApplicationEventPublisher
 * #publishEvent}) by {@link com.rider.rideservice.service.RideLifecycleLogger} every time it
 * writes a {@code ride_lifecycle_entries} audit row — one generic shape covering every
 * transition, since this service's lifecycle events are already dynamically named strings
 * (RideStateMachine's event vocabulary) rather than a fixed enum, unlike
 * Rider_BookingsAPI's per-event-type {@code RideLifecycleEvent} with its many static factory
 * methods. {@link RideLifecycleEventBridge} fans this out to Kafka topic {@code ride-lifecycle}
 * alongside — never instead of — the DB audit row and the existing STOMP broadcast.
 */
@Getter
@Builder
public class RideLifecycleEvent {
    private final String eventName;
    private final String rideId;
    /** The ride's driver when the publisher knows it; absent on older events and on rides with no driver. */
    private final String driverId;
    private final String fromStatus;
    private final String toStatus;
    private final String actorId;
    private final String actorRole;
    private final Map<String, Object> metadata;
    private final LocalDateTime occurredAt;
}
