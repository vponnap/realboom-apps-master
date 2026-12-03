package com.railcab.reports.archival.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ArchivalExecutionResult {
    private boolean skipped;
    private String message;
    private Instant startedAt;
    private Instant endedAt;
    private long hotToWarmMoved;
    private long warmToColdMoved;
    private long failed;
}
