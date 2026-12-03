package com.railcab.reports.domain.events;

import com.railcab.reports.generation.metadata.model.ReportsMetadata;

public record ReportJobLifecycleEvent(
        ReportJobLifecycleEventType eventType,
        ReportsMetadata metadata,
        String userId,
        String failureReason
) {
}
