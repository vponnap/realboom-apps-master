package com.railcab.reports.execution.retry;

import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import org.springframework.stereotype.Component;

/**
 * Default retry eligibility policy.
 */
@Component
public class DefaultReportRetryPolicy implements ReportRetryPolicy {

    @Override
    public boolean canRetry(ReportsMetadata metadata) {
        if (metadata == null) {
            return false;
        }
        if (!Boolean.TRUE.equals(metadata.getRetryable())) {
            return false;
        }
        Integer attemptCount = metadata.getAttemptCount();
        Integer maxRetries = metadata.getMaxRetries();
        if (attemptCount == null || maxRetries == null) {
            return false;
        }
        return attemptCount < maxRetries;
    }
}
