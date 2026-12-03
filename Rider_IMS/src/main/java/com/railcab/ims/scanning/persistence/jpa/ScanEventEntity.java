package com.railcab.ims.scanning.persistence.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.scanning.ScanEvent}.
 * Mapped to/from the domain class by {@code ScanEventJpaRepositoryAdapter}.
 *
 * <p>{@code id} is the client-supplied idempotency key (see {@code ScanEvent} javadoc) — the
 * primary key doubles as the "insert once, then always return the existing row" replay guard,
 * so no separate unique constraint is needed.
 */
@Entity
@Table(name = "scan_events")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScanEventEntity {

    @Id
    @Column(length = 100)
    private String id;

    @Column(name = "device_id", length = 100)
    private String deviceId;

    @Column(name = "raw_data", length = 500)
    private String rawData;

    @Column(name = "client_captured_at")
    private Instant clientCapturedAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;
}
