package com.rider.rideservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One consumed integration event ({@code ride_inbox_events}, V16): its id is the primary key, so an event that was acted
 * on is never acted on again (Kafka replay, redelivery after a crash).
 */
@Entity
@Table(name = "ride_inbox_events")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class RideInboxEventEntity {

    @Id
    @Column(name = "event_id", length = 128)
    private String eventId;

    @Column(name = "topic", length = 128, nullable = false)
    private String topic;

    @Column(name = "ride_id")
    private String rideId;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;
}
