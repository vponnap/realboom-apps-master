package com.railcab.config.coverage.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.config.coverage.config.CoverageProperties;
import com.railcab.config.coverage.domain.CoverageConstants;
import com.railcab.config.coverage.domain.CoverageDocumentValidator;
import com.railcab.config.coverage.domain.CoverageRun;
import com.railcab.config.coverage.domain.CoverageRunNotFoundException;
import com.railcab.config.coverage.domain.CoverageRunRepository;
import com.railcab.config.coverage.domain.CoverageRunSummary;
import com.railcab.config.coverage.domain.CoverageSummaryCalculator;

/**
 * Use cases of the code-coverage screen: upload a run, list runs, read one run. Coverage data is platform-wide, so
 * nothing here is tenant scoped. The uploader is always the authenticated caller passed in by the controller.
 */
@Service
public class CoverageRunService {

    private final CoverageRunRepository runs;
    private final CoverageProperties properties;
    private final Clock clock;

    public CoverageRunService(CoverageRunRepository runs, CoverageProperties properties, Clock clock) {
        this.runs = runs;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Validates and stores a run, then deletes runs beyond the newest {@code retainedRuns}. The run just stored is
     * never deleted by the retention pass, even when another run has the same timestamp.
     *
     * @param document   the collector document
     * @param uploadedBy user id of the caller
     * @return the stored run's summary
     * @throws com.railcab.config.coverage.domain.CoverageValidationException when the document is invalid
     */
    public CoverageRunSummary upload(Map<String, Object> document, String uploadedBy) {
        CoverageDocumentValidator.validate(document);
        CoverageSummaryCalculator.Counts counts = CoverageSummaryCalculator.compute(document);
        Map<?, ?> source = document.get(CoverageConstants.FIELD_SOURCE) instanceof Map<?, ?> m ? m : Map.of();
        Instant now = clock.instant();
        CoverageRunSummary summary = new CoverageRunSummary(UUID.randomUUID().toString(), now, uploadedBy,
                text(source.get(CoverageConstants.FIELD_GIT_BRANCH)), text(source.get(CoverageConstants.FIELD_GIT_COMMIT)), counts.projectCount(), counts.okCount(),
                counts.missingCount(), counts.belowFloorCount(), counts.atTargetCount());
        runs.save(new CoverageRun(summary, document));
        enforceRetention(summary.runId());
        return summary;
    }

    /** Newest-first summaries; the size is clamped to 1..{@link CoverageConstants#MAX_PAGE_SIZE}. */
    public CoveragePage list(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), CoverageConstants.MAX_PAGE_SIZE);
        return new CoveragePage(runs.findSummaries(safePage, safeSize), runs.count(), safePage, safeSize);
    }

    /** @throws CoverageRunNotFoundException when no run has this id */
    public CoverageRun get(String runId) {
        return runs.findById(runId).orElseThrow(() -> new CoverageRunNotFoundException(runId));
    }

    /** Deletes at most one bounded batch of runs older than the newest {@code retainedRuns}; idempotent. */
    private void enforceRetention(String protectedRunId) {
        int keep = properties.retainedRuns();
        List<String> ids = runs.newestRunIds(keep + CoverageConstants.RETENTION_BATCH);
        if (ids.size() <= keep) {
            return;
        }
        List<String> excess = new ArrayList<>(ids.subList(keep, ids.size()));
        excess.remove(protectedRunId);
        if (!excess.isEmpty()) {
            runs.deleteByIds(excess);
        }
    }

    private static String text(Object value) {
        return value instanceof String s ? s : null;
    }
}
