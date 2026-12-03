package com.railcab.ims.integration;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** §5.13 FR-INT-007: "Dead-lettered messages are visible, searchable, and replayable by an administrator with an audit entry." */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class DeadLetterMessage {
    private String id;
    private String sourceInterface;
    private String payload;
    private String errorReason;
    private Instant receivedAt;

    @Builder.Default
    private int retryCount = 0;

    @Builder.Default
    private boolean resolved = false;
}
