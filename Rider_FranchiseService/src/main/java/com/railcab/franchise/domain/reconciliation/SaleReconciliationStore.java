package com.railcab.franchise.domain.reconciliation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.railcab.franchise.domain.Paging;

/** Port that keeps the nightly reconciliation runs and their results (V26). Every call is per organization except the tenant scan. */
public interface SaleReconciliationStore {

    /**
     * Claims the (organization, day) run under a lease, creating it with {@code newId} the first time. Refused (empty) while another
     * instance holds an unexpired lease, or when the day was already checked at or after {@code recheckBefore} and did not fail.
     *
     * @return the run id when this caller may check the day now
     */
    Optional<String> claim(String tenantId, LocalDate day, String newId, Instant now, Instant leaseUntil, Instant recheckBefore);

    /** Replaces the run's results with this check's (in one transaction) and marks it MATCHED or MISMATCHED. */
    void complete(String tenantId, String runId, SaleReconciler.Result result, int maxStoredMismatches, Instant finishedAt);

    /** Marks the run FAILED with the reason; its earlier results stay. */
    void fail(String tenantId, String runId, String reason, Instant finishedAt);

    /** The days of the organization whose last check failed, since {@code since}. */
    List<LocalDate> failedDays(String tenantId, LocalDate since);

    /** Organizations with a failed run since {@code since}, at most {@code limit}. */
    List<String> tenantsWithFailedRuns(LocalDate since, int limit);

    /** Runs newest day first. */
    Paging.Result<ReconciliationRun> runs(String tenantId, Paging.Query page);

    Optional<ReconciliationRun> run(String tenantId, String runId);

    List<SaleReconciler.VerticalTotal> verticals(String tenantId, String runId);

    /** The stored mismatches of a run, by type then event id. */
    Paging.Result<SaleReconciler.Mismatch> mismatches(String tenantId, String runId, Paging.Query page);
}
