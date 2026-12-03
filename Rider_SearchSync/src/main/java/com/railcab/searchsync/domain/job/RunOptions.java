package com.railcab.searchsync.domain.job;

import java.time.Instant;

/**
 * What the operator asked for in this launch. Validated by {@code JobPlanner} before any read or write.
 *
 * @param mode    the mode
 * @param dryRun  read, transform and validate only; write, delete and advance nothing
 * @param from    DATE_RANGE start (inclusive)
 * @param to      DATE_RANGE end (exclusive)
 * @param tenant  restrict the run to one organization's rows/documents (optional)
 * @param confirm RECONCILE: really delete
 * @param runKey  identifies the batch job instance; the same key after a failure restarts it
 */
public record RunOptions(SyncMode mode, boolean dryRun, Instant from, Instant to, String tenant, boolean confirm,
                         String runKey) {

    /** Options for a plain run of a mode. */
    public static RunOptions of(SyncMode mode, String runKey) {
        return new RunOptions(mode, false, null, null, null, false, runKey);
    }

    /** The same options as a dry run. */
    public RunOptions asDryRun() {
        return new RunOptions(mode, true, from, to, tenant, confirm, runKey);
    }

    /** The same options restricted to one organization. */
    public RunOptions forTenant(String tenantId) {
        return new RunOptions(mode, dryRun, from, to, tenantId, confirm, runKey);
    }

    /** The same options with the confirm flag set. */
    public RunOptions confirmed() {
        return new RunOptions(mode, dryRun, from, to, tenant, true, runKey);
    }

    /** True when the run may write to the index or delete from it. */
    public boolean mutatesIndex() {
        return !dryRun && (mode.writesDocuments() || (mode == SyncMode.RECONCILE && confirm));
    }
}
