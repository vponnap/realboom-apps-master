package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.application.plan.Plan;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import com.railcab.searchsync.domain.job.IndexCheck;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.domain.store.WatermarkStore;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The first step of every job: checks and prepares the target before any read of the source. FULL creates the index only
 * if it is absent (same mapping as SearchAPI) and never deletes one. Every other mode refuses to create an index.
 */
public final class TargetPreparer {

    private static final Logger LOG = LoggerFactory.getLogger(TargetPreparer.class);

    private final SearchIndexGateway gateway;
    private final WatermarkStore watermarks;
    private final SyncSettings settings;

    public TargetPreparer(SearchIndexGateway gateway, WatermarkStore watermarks, SyncSettings settings) {
        this.gateway = gateway;
        this.watermarks = watermarks;
        this.settings = settings;
    }

    /** Prepares the target for the run and sets the run's read window. */
    public void prepare(Plan plan, RunContext run) {
        String index = plan.job().target().index();
        SyncMode mode = plan.options().mode();
        boolean exists = gateway.exists(index);
        if (mode == SyncMode.FULL) {
            if (!exists) {
                if (plan.options().dryRun()) {
                    LOG.info("dry run: would create index {}", index);
                } else {
                    gateway.create(index, settings.indexShards(), settings.indexReplicas());
                    LOG.info("created index {}", index);
                }
            }
        } else if (!exists) {
            throw new IllegalStateException(mode + " never creates an index and " + index + " does not exist; run FULL first");
        }
        if (mode == SyncMode.DATE_RANGE && exists && gateway.concreteIndices(index).size() != 1) {
            throw new IllegalStateException("DATE_RANGE requires exactly one concrete target index but " + index
                    + " resolves to " + gateway.concreteIndices(index));
        }
        if (mode.readsByUpdatedAt() && plan.job().source().indexCheck() == IndexCheck.ENFORCE) {
            plan.source().verifyUpdatedAtIndex(plan.job().source());
            if (plan.job().source().hasArchive()) {
                plan.source().verifyUpdatedAtIndex(plan.job().source().asArchive());
            }
        }
        run.readFrom(readFrom(plan));
        if (mode == SyncMode.INCREMENTAL) {
            LOG.info("incremental from {} (overlap {})", run.readFrom(), settings.overlap());
        }
    }

    /**
     * Where the run starts reading by updated-at: the stored watermark minus the overlap (INCREMENTAL), the requested start
     * (DATE_RANGE), or null. Also asked when the read step opens, so a restarted run (whose prepare step is not repeated)
     * gets the same window.
     */
    public Instant readFrom(Plan plan) {
        SyncMode mode = plan.options().mode();
        if (mode == SyncMode.INCREMENTAL) {
            Instant watermark = watermarks.find(plan.job().name(), plan.watermarkScope()).orElseThrow(
                    () -> new IllegalStateException("no watermark stored for job " + plan.job().name() + " (scope "
                            + plan.watermarkScope() + "); run FULL first"));
            return WatermarkPolicy.readFrom(watermark, settings.overlap());
        }
        return mode == SyncMode.DATE_RANGE ? plan.options().from() : null;
    }
}
