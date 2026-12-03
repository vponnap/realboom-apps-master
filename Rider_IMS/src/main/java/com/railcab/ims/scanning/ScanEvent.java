package com.railcab.ims.scanning;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.11 FR-SCN-003/004: a journaled scan, keyed by a client-generated event id so replaying the
 * same offline-queued scan twice produces exactly one stored result (idempotent replay) rather than
 * being reprocessed. {@code id} IS the client's event id — the unique constraint that makes replay
 * idempotent is simply "insert once, then always return the existing row." The parsed elements are
 * deliberately NOT stored — parsing is a pure function of {@code rawData}, so a replay just re-runs
 * {@link Gs1Parser} rather than needing a structured-list persistence mapping for the result.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScanEvent {
    private String id;
    private String deviceId;
    private String rawData;
    private Instant clientCapturedAt;
    private Instant receivedAt;
}
