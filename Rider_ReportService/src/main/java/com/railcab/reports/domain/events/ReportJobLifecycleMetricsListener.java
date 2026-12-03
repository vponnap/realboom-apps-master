package com.railcab.reports.domain.events;

import com.railcab.reports.observability.ReportsMetrics;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ReportJobLifecycleMetricsListener {

    private final ReportsMetrics reportsMetrics;

    public ReportJobLifecycleMetricsListener(ReportsMetrics reportsMetrics) {
        this.reportsMetrics = reportsMetrics;
    }

    @EventListener
    public void onJobLifecycleEvent(ReportJobLifecycleEvent event) {
        if (event == null || event.eventType() == null) {
            return;
        }
        reportsMetrics.recordReportJobLifecycleEvent(event.eventType().name());
    }
}
