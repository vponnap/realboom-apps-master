package com.railcab.config.qa.adapter.out.jpa;

import java.time.Instant;

/** Closed projection: selects only the index columns, never the scenarios. */
public interface QaRunSummaryRow {

    String getId();

    String getEnvironment();

    String getTags();

    String getStatus();

    int getTotal();

    int getPassed();

    int getFailed();

    int getSkipped();

    long getDurationMs();

    Instant getStartedAt();

    String getJenkinsJob();

    int getJenkinsBuildNumber();

    String getJenkinsUrl();

    String getDocumentId();

    Instant getCreatedAt();

    String getRelease();

    String getSuite();

    String getWorkspace();

    String getTestSetId();

    String getTriggeredBy();

    String getReportUrl();
}
