package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.application.plan.Plan;
import com.railcab.searchsync.domain.error.RejectedRecordsException;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.store.RejectedRecordStore;
import com.railcab.searchsync.domain.store.WatermarkStore;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The last step of a writing job: makes the documents searchable, fails the job when records were rejected or documents
 * are missing from the target, and only then advances the watermark (so a failed, rejected or dry run never does).
 */
public final class FinishService {

    private static final Logger LOG = LoggerFactory.getLogger(FinishService.class);

    private final SearchIndexGateway gateway;
    private final WatermarkStore watermarks;
    private final RejectedRecordStore rejected;

    public FinishService(SearchIndexGateway gateway, WatermarkStore watermarks, RejectedRecordStore rejected) {
        this.gateway = gateway;
        this.watermarks = watermarks;
        this.rejected = rejected;
    }

    /** Validates the run and advances the watermark. */
    public void finish(Plan plan, RunContext run) {
        String index = plan.job().target().index();
        boolean dry = plan.options().dryRun();
        if (!dry) {
            gateway.refresh(index);
        }
        // the store also holds what a restarted run's earlier attempt rejected, which this attempt's counters never saw
        long rejectedCount = Math.max(run.rejected(), rejected.countForRun(run.runId()));
        if (rejectedCount > 0) {
            throw new RejectedRecordsException(rejectedCount + " records were rejected in run " + run.runId()
                    + "; inspect searchsync_rejected where run_id = '" + run.runId() + "'");
        }
        if (!dry) {
            checkCounts(plan, run, index);
        }
        if (dry) {
            LOG.info("dry run complete: {} (nothing written, no watermark change)", run.summary());
            return;
        }
        advanceWatermark(plan, run);
        LOG.info("sync complete: {}", run.summary());
    }

    private void checkCounts(Plan plan, RunContext run, String index) {
        long target = gateway.count(index, plan.job().model(), plan.options().tenant());
        LOG.info("target count model={} tenant={} documents={}", plan.job().model(),
                plan.options().tenant() == null ? "*" : plan.options().tenant(), target);
        if (plan.options().mode() != SyncMode.FULL || plan.job().source().hasArchive()) {
            return;
        }
        double allowedMissing = run.transformed() * plan.job().tuning().countTolerance();
        if (target < run.transformed() - allowedMissing) {
            throw new RejectedRecordsException("target holds " + target + " documents of " + plan.job().model() + " but "
                    + run.transformed() + " were written (tolerance " + plan.job().tuning().countTolerance() + ")");
        }
    }

    private void advanceWatermark(Plan plan, RunContext run) {
        SyncMode mode = plan.options().mode();
        boolean tracks = (mode == SyncMode.FULL || mode == SyncMode.INCREMENTAL)
                && plan.job().source().updatedAt() != null && !plan.job().source().updatedAt().isBlank();
        if (!tracks) {
            return;
        }
        Instant candidate = WatermarkPolicy.candidate(run.maxUpdated(), run.startedAt());
        if (candidate == null) {
            LOG.info("no row with an updated-at was read; watermark unchanged");
            return;
        }
        Instant current = watermarks.find(plan.job().name(), plan.watermarkScope()).orElse(null);
        if (current != null && !candidate.isAfter(current) && mode == SyncMode.INCREMENTAL) {
            return;
        }
        watermarks.save(plan.job().name(), plan.watermarkScope(), candidate, run.runId());
        run.metrics().watermarkLag(plan.job().name(), plan.job().model(), WatermarkPolicy.lag(run.clock().instant(), candidate));
        LOG.info("watermark advanced to {}", candidate);
    }
}
