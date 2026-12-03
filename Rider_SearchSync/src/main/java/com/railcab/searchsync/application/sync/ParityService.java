package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.application.mapping.DocumentFactory;
import com.railcab.searchsync.application.mapping.FieldMapper;
import com.railcab.searchsync.application.plan.Plan;
import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.error.InvalidRecordException;
import com.railcab.searchsync.domain.error.ParityMismatchException;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.SyncConstants;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceCursorReader;
import com.railcab.searchsync.domain.source.SourceRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The parity check ({@code --mode=PARITY}): samples the first N source rows (by key, deterministic), builds their
 * documents exactly as a sync would, reads the same ids back from the index and compares the mapped slots. It is the
 * guard against drift between a job's mapping and what the owning service (or an earlier sync) really wrote.
 */
public final class ParityService {

    private static final Logger LOG = LoggerFactory.getLogger(ParityService.class);

    private final SearchIndexGateway gateway;
    private final SyncSettings settings;
    private final DocumentFactory documents;

    public ParityService(SearchIndexGateway gateway, SyncSettings settings, DocumentFactory documents) {
        this.gateway = gateway;
        this.settings = settings;
        this.documents = documents;
    }

    /** The result of a parity check. */
    public record Report(int compared, int matching, int missing, int different, List<String> examples) {
    }

    /**
     * Runs the check.
     *
     * @throws ParityMismatchException when the share of missing or different documents exceeds the tolerance
     */
    public Report run(Plan plan, RunContext run) {
        JobSpec job = plan.job();
        List<SearchDocument> expected = sample(plan, run);
        List<String> slots = FieldMapper.mappedSlots(job);
        int matching = 0;
        int missing = 0;
        int different = 0;
        List<String> examples = new ArrayList<>();
        for (int from = 0; from < expected.size(); from += SyncConstants.RECONCILE_PAGE_SIZE) {
            List<SearchDocument> chunk = expected.subList(from, Math.min(expected.size(), from + SyncConstants.RECONCILE_PAGE_SIZE));
            Map<String, Map<String, Object>> stored = gateway.sources(job.target().index(), chunk.stream().map(SearchDocument::id).toList());
            for (SearchDocument doc : chunk) {
                Map<String, Object> source = stored.get(doc.id());
                if (source == null) {
                    missing++;
                    note(examples, doc.id() + " is missing from the index");
                    continue;
                }
                List<String> diffs = ParityComparator.differences(doc, source, slots);
                if (diffs.isEmpty()) {
                    matching++;
                } else {
                    different++;
                    note(examples, doc.id() + " differs: " + diffs);
                }
            }
        }
        Report report = new Report(expected.size(), matching, missing, different, List.copyOf(examples));
        LOG.info("parity compared={} matching={} missing={} different={}", report.compared(), matching, missing, different);
        examples.forEach(example -> LOG.warn("parity: {}", example));
        double bad = expected.isEmpty() ? 0 : (double) (missing + different) / expected.size();
        if (bad > settings.parityTolerance()) {
            throw new ParityMismatchException(job.name() + ": " + (missing + different) + " of " + expected.size()
                    + " sampled documents are missing or differ (tolerance " + settings.parityTolerance() + ")");
        }
        return report;
    }

    private List<SearchDocument> sample(Plan plan, RunContext run) {
        List<SearchDocument> sampled = new ArrayList<>();
        int wanted = settings.paritySampleSize();
        ReadRequest request = new ReadRequest(null, null, false, plan.options().tenant(), null,
                Math.min(plan.job().tuning().fetchSize(), wanted));
        try (SourceCursorReader reader = plan.source().open(plan.job().source(), request)) {
            SourceRecord record;
            while (sampled.size() < wanted && (record = reader.next()) != null) {
                run.onRead(record.updatedAt());
                try {
                    sampled.add(documents.build(plan.job(), record));
                } catch (InvalidRecordException e) {
                    LOG.warn("parity sample skipped a row: {}", e.getMessage());
                }
            }
        }
        return sampled;
    }

    private static void note(List<String> examples, String text) {
        if (examples.size() < SyncConstants.PARITY_REPORTED_DIFFERENCES) {
            examples.add(text);
        }
    }
}
