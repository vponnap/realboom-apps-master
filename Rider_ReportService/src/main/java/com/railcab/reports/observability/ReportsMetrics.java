package com.railcab.reports.observability;

import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@Component
public class ReportsMetrics {

    private final MeterRegistry meterRegistry;

    public ReportsMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void recordReportConfigCreate(boolean success, boolean autoSave, long durationMs) {
        String autoSaveTag = autoSave ? "true" : "false";
        Counter.builder("reports.report_config.create.total")
                .description("Total create report-config API calls")
                .tag("outcome", success ? "success" : "failure")
                .tag("autosave", autoSaveTag)
                .register(meterRegistry)
                .increment();

        Timer.builder("reports.report_config.create.duration")
                .description("Create report-config API duration")
                .tag("autosave", autoSaveTag)
                .register(meterRegistry)
                .record(durationMs, TimeUnit.MILLISECONDS);
    }

    public void recordReportTrigger(boolean success, long durationMs) {
        Counter.builder("reports.report.trigger.total")
                .description("Total manual report trigger API calls")
                .tag("outcome", success ? "success" : "failure")
                .register(meterRegistry)
                .increment();

        Timer.builder("reports.report.trigger.duration")
                .description("Manual report trigger API duration")
                .register(meterRegistry)
                .record(durationMs, TimeUnit.MILLISECONDS);
    }

    public void recordReportJobCreate(boolean success, long durationMs) {
        Counter.builder("reports.report_job.create.total")
                .description("Total report job create API calls")
                .tag("outcome", success ? "success" : "failure")
                .register(meterRegistry)
                .increment();

        Timer.builder("reports.report_job.create.duration")
                .description("Report job create API duration")
                .register(meterRegistry)
                .record(durationMs, TimeUnit.MILLISECONDS);
    }

    public void recordReportJobLifecycleEvent(String eventType) {
        Counter.builder("reports.report_job.lifecycle.total")
                .description("Domain event count for report job lifecycle transitions")
                .tag("event", eventType)
                .register(meterRegistry)
                .increment();
    }
}
