package com.rider.rideservice.entity;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Child table for the ride's append-only audit trail — real FK to ride_requests,
 * inserted directly by RideLifecycleLogger (never cascaded through the parent's save()).
 * metadataJson stores an arbitrary JSON blob (serialized Map) — kept as TEXT to avoid
 * a JSON-column dependency for this trimmed-down microservice.
 */
@Entity
@Table(name = "ride_lifecycle_entries")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RideLifecycleEntryEntity {

    @Id
    private String id;

    @JsonPropertyDescription("FK to ride_requests.id — never enforced via a JPA relationship, see class javadoc.")
    @Column(name = "ride_id", nullable = false)
    private String rideId;

    @JsonPropertyDescription("Machine name of the lifecycle event, e.g. \"driver_assigned\" — matches RideStateMachine's event vocabulary.")
    @Column(name = "event_name")
    private String eventName;

    @JsonPropertyDescription("RideStatus name before this event, or null for the ride's first entry.")
    @Column(name = "from_status")
    private String fromStatus;

    @JsonPropertyDescription("RideStatus name after this event.")
    @Column(name = "to_status")
    private String toStatus;

    @JsonPropertyDescription("Id of whoever/whatever triggered the event (customer/driver id, or a system identifier).")
    @Column(name = "actor_id")
    private String actorId;

    @JsonPropertyDescription("USER | DRIVER | SYSTEM")
    @Column(name = "actor_role")
    private String actorRole;

    @JsonPropertyDescription("Arbitrary event-specific context, serialized as JSON text (e.g. {\"reason\": \"...\", \"fee\": 0.0}).")
    @Column(name = "metadata_json")
    private String metadataJson;

    @JsonPropertyDescription("Server timestamp when this entry was recorded.")
    @Column(name = "occurred_at")
    private LocalDateTime occurredAt;

    @JsonPropertyDescription("Milliseconds since this ride's previous lifecycle entry; null for the first entry.")
    @Column(name = "duration_from_prev_event_ms")
    private Long durationFromPrevEventMs;

    @JsonPropertyDescription("Reserved for a future SLA-tracking feature; not currently populated by RideLifecycleLogger.")
    @Column(name = "expected_sla_ms")
    private Long expectedSlaMs;

    @JsonPropertyDescription("Reserved for a future SLA-tracking feature; not currently populated by RideLifecycleLogger.")
    @Column(name = "sla_breached")
    private Boolean slaBreached;

    @JsonPropertyDescription("Organization (tenant) this lifecycle entry belongs to; null for records created before organizations existed.")
    @Column(name = "tenant_id")
    private String tenantId;
}
