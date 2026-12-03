package com.railcab.config.outbox.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A change event written in the same transaction as the change and published later by the relay job. */
@Entity
@Table(name = "config_outbox")
@Getter
@Setter
public class ConfigOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    /** JSON text: {@code {version, keys, scopeType, scopeId}}. */
    @Column(name = "payload", nullable = false, columnDefinition = "text")
    private String payload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Null until the relay has published the event. */
    @Column(name = "published_at")
    private Instant publishedAt;
}
