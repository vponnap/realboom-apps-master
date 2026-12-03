package com.railcab.reports.util.report;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.railcab.reports.generation.metadata.model.ReportsMetadata;

/**
 * Updates ETA fields for running report executions.
 */
@Component
public class ReportEtaEstimator {

    /**
     * Updates estimated remaining time fields.
     */
    public void updateEta(ReportsMetadata metadata) {
        if (metadata.getEstimatedTotalRecords() == null || metadata.getAvgTps() == null
                || metadata.getAvgTps() <= 0) {
            return;
        }
        long processed = metadata.getRecordsProcessed();
        long total = metadata.getEstimatedTotalRecords();
        if (processed >= total) {
            metadata.setEstimatedRemainingMs(0L);
            metadata.setEtaTimestamp(Instant.now());
            return;
        }
        long remaining = total - processed;
        long remainingMs = (long) ((remaining / metadata.getAvgTps()) * 1000);
        metadata.setEstimatedRemainingMs(remainingMs);
        metadata.setEtaTimestamp(Instant.now().plusMillis(remainingMs));
    }
}

