package com.rider.rideservice.service;

import com.rider.rideservice.security.TenantAccess;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.entity.RideLifecycleEntryEntity;
import com.rider.rideservice.events.RideLifecycleEvent;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideLifecycleEntryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Appends one audit-trail row per lifecycle event to ride_lifecycle_entries.
 * Ported from the monolith's RideLifecycleLogger/RideLifecycleEventBridge —
 * inserted directly via the repository, never cascaded through the ride's own save().
 * <p>
 * Also publishes a {@link RideLifecycleEvent} (a plain Spring {@code ApplicationEvent}) after
 * every insert, which {@code com.rider.rideservice.events.RideLifecycleEventBridge} fans out to
 * Kafka — this class itself stays unaware of Kafka/any external bus, same separation of
 * concerns the monolith's own RideLifecycleEventBridge existed for.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RideLifecycleLogger {

    private final RideLifecycleEntryRepository lifecycleEntryRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher applicationEventPublisher;

    /** Records an event of a ride with no driver to report; the published event then carries no driverId. */
    public void log(String rideId, String eventName, RideStatus from, RideStatus to,
                     String actorId, String actorRole, Map<String, Object> metadata) {
        log(rideId, eventName, from, to, actorId, actorRole, metadata, null);
    }

    /**
     * Appends the audit row and publishes the event.
     *
     * @param driverId the ride's driver, carried on the published event so a consumer that only needs the driver
     *                 does not have to call back; not stored in the audit row
     */
    public void log(String rideId, String eventName, RideStatus from, RideStatus to,
                     String actorId, String actorRole, Map<String, Object> metadata, String driverId) {
        // Stored precision is microseconds; rows are read back ordered by occurred_at, so two events of one ride
        // must never share a stored timestamp or their order would be arbitrary.
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        Long durationSincePrev = null;

        Optional<RideLifecycleEntryEntity> latest = lifecycleEntryRepository.findLatestByRideId(rideId);
        if (latest.isPresent()) {
            LocalDateTime prev = latest.get().getOccurredAt();
            if (prev != null) {
                if (!now.isAfter(prev)) {
                    now = prev.truncatedTo(ChronoUnit.MICROS).plus(1, ChronoUnit.MICROS);
                }
                durationSincePrev = java.time.Duration.between(prev, now).toMillis();
            }
        }

        // The caller's organization; a background step with no caller continues the organization of the ride's earlier entries.
        String tenantId = TenantAccess.stamp();
        if (tenantId == null && latest.isPresent()) {
            tenantId = latest.get().getTenantId();
        }

        String metadataJson = null;
        if (metadata != null && !metadata.isEmpty()) {
            try {
                metadataJson = objectMapper.writeValueAsString(metadata);
            } catch (JsonProcessingException e) {
                log.warn("Failed to serialize lifecycle metadata for ride {}: {}", rideId, e.getMessage());
            }
        }

        RideLifecycleEntryEntity entry = RideLifecycleEntryEntity.builder()
                .id(UUID.randomUUID().toString())
                .rideId(rideId)
                .eventName(eventName)
                .fromStatus(from != null ? from.name() : null)
                .toStatus(to != null ? to.name() : null)
                .actorId(actorId)
                .actorRole(actorRole)
                .metadataJson(metadataJson)
                .occurredAt(now)
                .durationFromPrevEventMs(durationSincePrev)
                .tenantId(tenantId)
                .build();

        lifecycleEntryRepository.save(entry);

        applicationEventPublisher.publishEvent(RideLifecycleEvent.builder()
                .eventName(eventName)
                .rideId(rideId)
                .driverId(driverId)
                .fromStatus(entry.getFromStatus())
                .toStatus(entry.getToStatus())
                .actorId(actorId)
                .actorRole(actorRole)
                .metadata(metadata)
                .occurredAt(now)
                .build());
    }
}
