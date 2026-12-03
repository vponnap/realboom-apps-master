package com.railcab.config.coverage.adapter.in.web;

import java.time.Instant;
import java.util.Map;

import com.railcab.config.coverage.domain.CoverageRun;
import com.railcab.config.coverage.domain.CoverageRunSummary;

/** Response shapes of the coverage API. */
public final class CoverageDtos {

    private CoverageDtos() {
    }

    /** Server-computed counts of a run. */
    public record SummaryCounts(int projectCount, int okCount, int missingCount, int belowFloorCount,
                                int atTargetCount) {
        static SummaryCounts of(CoverageRunSummary s) {
            return new SummaryCounts(s.projectCount(), s.okCount(), s.missingCount(), s.belowFloorCount(),
                    s.atTargetCount());
        }
    }

    /** Result of an upload. */
    public record UploadResponse(String runId, Instant createdAt, SummaryCounts summary) {
        static UploadResponse of(CoverageRunSummary s) {
            return new UploadResponse(s.runId(), s.createdAt(), SummaryCounts.of(s));
        }
    }

    /** One row of the run list (no document). */
    public record RunSummaryResponse(String runId, Instant createdAt, String uploadedBy, String gitBranch,
                                     String gitCommit, SummaryCounts summary) {
        static RunSummaryResponse of(CoverageRunSummary s) {
            return new RunSummaryResponse(s.runId(), s.createdAt(), s.uploadedBy(), s.gitBranch(), s.gitCommit(),
                    SummaryCounts.of(s));
        }
    }

    /** One run with its full document. */
    public record RunDetailResponse(String runId, Instant createdAt, String uploadedBy, String gitBranch,
                                    String gitCommit, SummaryCounts summary, Map<String, Object> document) {
        static RunDetailResponse of(CoverageRun run) {
            CoverageRunSummary s = run.summary();
            return new RunDetailResponse(s.runId(), s.createdAt(), s.uploadedBy(), s.gitBranch(), s.gitCommit(),
                    SummaryCounts.of(s), run.document());
        }
    }
}
