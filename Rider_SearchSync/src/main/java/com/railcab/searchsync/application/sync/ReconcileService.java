package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.application.plan.Plan;
import com.railcab.searchsync.domain.error.SafetyAbortException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.index.ScannedDocument;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.SyncConstants;
import com.railcab.searchsync.domain.job.SyncSettings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds documents of the job's model (and, when scoped, tenant) whose source row no longer exists and deletes them.
 *
 * <p>Safety: pass one only counts and collects (at most {@code maxDeletions + 1} ids); it aborts, deleting nothing, when
 * the stale count exceeds the absolute limit or, above a small floor, the allowed share of the scanned documents. The
 * default is a dry run; deleting needs an explicit confirm and no dry-run flag. Only documents whose {@code model} is the
 * job's model (and whose {@code ownerKey} is the tenant, when given) are ever considered: the query filters on both and
 * every returned hit is checked again.
 */
public final class ReconcileService {

    private static final Logger LOG = LoggerFactory.getLogger(ReconcileService.class);

    private final SearchIndexGateway gateway;
    private final SyncSettings settings;
    private final Sleeper sleeper;

    public ReconcileService(SearchIndexGateway gateway, SyncSettings settings, Sleeper sleeper) {
        this.gateway = gateway;
        this.settings = settings;
        this.sleeper = sleeper;
    }

    /** What a reconcile found and did. */
    public record Report(long scanned, long stale, long deleted, List<String> sample) {
    }

    /**
     * Runs the reconcile.
     *
     * @throws SafetyAbortException when the stale count is over a threshold, or deletion is requested but not allowed
     */
    public Report run(Plan plan, RunContext run) {
        JobSpec job = plan.job();
        String index = job.target().index();
        String tenant = plan.options().tenant();
        List<ScannedDocument> stale = new ArrayList<>();
        long staleCount = 0;
        long scanned = 0;
        String after = null;
        while (true) {
            List<ScannedDocument> page = gateway.scan(index, job.model(), tenant, after, SyncConstants.RECONCILE_PAGE_SIZE);
            if (page.isEmpty()) {
                break;
            }
            for (ScannedDocument doc : page) {
                requireInScope(job, tenant, doc);
            }
            Set<String> existing = existing(plan, page);
            for (ScannedDocument doc : page) {
                if (!existing.contains(doc.modelKey())) {
                    staleCount++;
                    if (stale.size() <= settings.maxDeletions()) {
                        stale.add(doc);
                    }
                }
            }
            scanned += page.size();
            after = page.get(page.size() - 1).modelKey();
            if (page.size() < SyncConstants.RECONCILE_PAGE_SIZE) {
                break;
            }
        }
        run.metrics().reconcileStale(job.name(), job.model(), staleCount);
        LOG.info("reconcile scanned={} stale={} model={} tenant={}", scanned, staleCount, job.model(), tenant == null ? "*" : tenant);
        enforceThresholds(job, scanned, staleCount);
        List<String> sample = stale.stream().limit(SyncConstants.PARITY_REPORTED_DIFFERENCES).map(ScannedDocument::id).toList();
        if (plan.options().dryRun() || !plan.options().confirm()) {
            LOG.info("reconcile dry run: {} stale documents NOT deleted (pass --confirm to delete), e.g. {}", staleCount, sample);
            return new Report(scanned, staleCount, 0, sample);
        }
        long deleted = delete(plan, run, stale);
        gateway.refresh(index);
        run.metrics().reconcileDeleted(job.name(), job.model(), deleted);
        LOG.info("reconcile deleted {} documents", deleted);
        return new Report(scanned, staleCount, deleted, sample);
    }

    private void enforceThresholds(JobSpec job, long scanned, long staleCount) {
        if (staleCount > settings.maxDeletions()) {
            throw new SafetyAbortException("reconcile of " + job.name() + " found " + staleCount + " stale documents, above the limit of "
                    + settings.maxDeletions() + "; nothing was deleted. Check the source connection and filter first.");
        }
        if (staleCount > SyncConstants.RECONCILE_RATIO_FLOOR && scanned > 0
                && (double) staleCount / scanned > settings.maxDeletionRatio()) {
            throw new SafetyAbortException("reconcile of " + job.name() + " would delete " + staleCount + " of " + scanned
                    + " documents, above the allowed share of " + settings.maxDeletionRatio() + "; nothing was deleted.");
        }
    }

    private Set<String> existing(Plan plan, List<ScannedDocument> page) {
        List<String> keys = page.stream().map(ScannedDocument::modelKey).toList();
        Set<String> found = new HashSet<>(plan.source().existingKeys(plan.job().source(), keys));
        if (plan.job().source().hasArchive()) {
            found.addAll(plan.source().existingKeys(plan.job().source().asArchive(), keys));
        }
        return found;
    }

    private long delete(Plan plan, RunContext run, List<ScannedDocument> stale) {
        JobSpec job = plan.job();
        String index = job.target().index();
        // The source may have changed since the scan: confirm each candidate is still gone right before deleting it.
        List<ScannedDocument> confirmed = new ArrayList<>();
        for (int from = 0; from < stale.size(); from += SyncConstants.RECONCILE_PAGE_SIZE) {
            List<ScannedDocument> chunk = stale.subList(from, Math.min(stale.size(), from + SyncConstants.RECONCILE_PAGE_SIZE));
            Set<String> existing = existing(plan, chunk);
            chunk.stream().filter(d -> !existing.contains(d.modelKey())).forEach(confirmed::add);
        }
        ActionFactory actions = ActionFactory.forDeletes(job, index);
        BoundedBulkSender sender = new BoundedBulkSender(gateway, Retries.of(job.tuning()), sleeper, run, index);
        List<BulkAction> deletes = confirmed.stream().map(d -> actions.delete(d.id())).toList();
        return sender.send(deletes);
    }

    private static void requireInScope(JobSpec job, String tenant, ScannedDocument doc) {
        boolean sameModel = job.model().equalsIgnoreCase(doc.model());
        boolean sameTenant = tenant == null || tenant.equals(doc.ownerKey());
        if (!sameModel || !sameTenant) {
            throw new IllegalStateException("the index scan returned " + doc.id() + " (model " + doc.model() + ", owner "
                    + doc.ownerKey() + ") outside the scope of job " + job.name() + "; refusing to continue");
        }
    }
}
