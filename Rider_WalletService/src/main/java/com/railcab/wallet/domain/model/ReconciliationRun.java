package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Result of one reconciliation run (design section 8.4). Reconciliation never corrects anything.
 *
 * @param id              run id
 * @param startedAt       start
 * @param finishedAt      end, or null while running
 * @param status          RUNNING, PASSED or FAILED
 * @param accountsChecked number of accounts recomputed
 * @param mismatches      failed invariants
 */
public record ReconciliationRun(UUID id, Instant startedAt, Instant finishedAt, ReconciliationStatus status,
                                int accountsChecked, List<ReconciliationMismatch> mismatches) {
}
