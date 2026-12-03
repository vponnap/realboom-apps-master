package com.railcab.config.coverage.adapter.out.jpa;

import java.time.Instant;

/** Closed projection: selects only the index columns, never the document. */
public interface CoverageRunSummaryRow {

    String getRunId();

    Instant getCreatedAt();

    String getUploadedBy();

    String getGitBranch();

    String getGitCommit();

    int getProjectCount();

    int getOkCount();

    int getMissingCount();

    int getBelowFloorCount();

    int getAtTargetCount();
}
