package com.railcab.franchise.domain.reconciliation;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One organization's reconciliation of one UTC day: one row per (organization, day), rechecked in place on later nights (so a rerun
 * never adds a second result). The counts are those of the last finished check; {@code failureReason} is set while it is FAILED.
 */
public record ReconciliationRun(String id, String tenantId, LocalDate businessDay, ReconciliationRunStatus status, int attempts,
                                Instant startedAt, Instant finishedAt, int franchiseEvents, int walletEvents, int matched, int mismatches,
                                boolean truncated, String failureReason) {
}
