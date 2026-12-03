package com.railcab.reports.execution.retry;

import com.railcab.reports.generation.metadata.model.ReportsMetadata;

/**
 * Policy contract to decide whether report retry is currently allowed.
 */
public interface ReportRetryPolicy {

    boolean canRetry(ReportsMetadata metadata);
}
