package com.railcab.reports.execution.scheduler;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.constants.EnumHelper.ReportExecutionMode;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.execution.pipeline.ReportExecutionPipeline;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import com.railcab.reports.tenant.TenantSweeper;
import lombok.extern.slf4j.Slf4j;

/**
 * Schedules and dispatches reports based on configurations.
 */
@Component
@Slf4j
public class ReportScheduler {

    private final ReportsConfigurationRepository reportsConfigurationRepository;
    private final ReportExecutionPipeline pipeline;
    private final Executor reportSchedulerExecutor;
    private final ObjectMapper objectMapper;
    private final TenantSweeper tenantSweeper;

    public ReportScheduler(ReportsConfigurationRepository reportsConfigurationRepository,
            @Lazy ReportExecutionPipeline pipeline,
            @Qualifier("reportSchedulerExecutor") Executor reportSchedulerExecutor,
            ObjectMapper objectMapper, TenantSweeper tenantSweeper) {
        this.tenantSweeper = tenantSweeper;
        this.reportsConfigurationRepository = reportsConfigurationRepository;
        this.pipeline = pipeline;
        this.reportSchedulerExecutor = reportSchedulerExecutor;
        this.objectMapper = objectMapper;
    }

    /**
     * Dispatches scheduled reports asynchronously.
     */
    public CompletableFuture<Void> triggerScheduledReportsAsync() {
        LocalDateTime now = LocalDateTime.now(ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA));
        // Every organization's schedules are checked, each with its own organization bound; the report runs it submits
        // keep that organization (the executor carries it, see TenantContextTaskDecorator).
        List<CompletableFuture<Void>> all = new ArrayList<>();
        tenantSweeper.forEachTenant(tenantId -> all.addAll(triggerForCurrentTenant(now)));
        return CompletableFuture.allOf(all.toArray(new CompletableFuture[0]));
    }

    private List<CompletableFuture<Void>> triggerForCurrentTenant(LocalDateTime now) {
        // log.info(ReportsConstants.LOG_SCHEDULER_TRIGGERED, now);
        List<ReportsConfiguration> reportConfigs = reportsConfigurationRepository.findAll();
        if (reportConfigs == null || reportConfigs.isEmpty()) {
            // log.info(ReportsConstants.LOG_SCHEDULER_NO_CONFIGS);
            return List.of();
        }
        // log.info(ReportsConstants.LOG_SCHEDULER_CONFIGS_COUNT, reportConfigs.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (ReportsConfiguration config : reportConfigs) {
            String productName = config.getProductName();
            List<ReportSpec> specs = config.getReportSpecifications();
            if (specs == null || specs.isEmpty()) {
                // log.info(ReportsConstants.LOG_SCHEDULER_NO_SPECS, productName);
                continue;
            }
            // log.info(ReportsConstants.LOG_SCHEDULER_PROCESS_PRODUCT, productName, specs.size());
            for (ReportSpec spec : specs) {
                if (!spec.supportsExecutionMode(ReportExecutionMode.SCHEDULER)) {
                    continue;
                }
                List<ReportScheduleConfig> schedules = spec.getSchedules();
                if (schedules != null && !schedules.isEmpty()) {
                    for (ReportScheduleConfig schedule : schedules) {
                        if (!schedule.shouldRunNow(now)) {
                            continue;
                        }
                        ReportSpec scheduledSpec = objectMapper.convertValue(spec, ReportSpec.class);
                        schedule.applyTo(scheduledSpec);
                        futures.add(CompletableFuture.runAsync(
                                () -> pipeline.executeReport(config, scheduledSpec, productName, now, true, null),
                                reportSchedulerExecutor));
                    }
                    continue;
                }

                boolean shouldRun = spec.shouldRunNow(now);

                // log.info("Checking report: {}", spec.getOutputFileName());
                // log.info("Current time: {}", now);
                // log.info("Cron expression: {}", spec.getCronExpression());
                // log.info("Last executed at: {}", spec.getLastExecutedAt());
                // log.info("Should run now? {}", shouldRun);

				if (!shouldRun) {
					// log.info("Skipping report {} - cron not matched", spec.getOutputFileName());
					continue;
				}

                // log.info(ReportsConstants.LOG_SCHEDULER_SCHEDULE_REPORT,
                //         productName, spec.getOutputFileName(),
                //         spec.getReportCode(), now);

				ReportSpec scheduledSpec = objectMapper.convertValue(spec, ReportSpec.class);
				applySchedulerFrequency(scheduledSpec);
				futures.add(CompletableFuture.runAsync(
						() -> pipeline.executeReport(config, scheduledSpec, productName, now, false, null),
						reportSchedulerExecutor));
			}

		}
		return futures;
	}

	private void applySchedulerFrequency(ReportSpec spec) {
		if (spec.getSchedulerFrequency() != null) {
			spec.setReportFrequency(spec.getSchedulerFrequency());
		}
	}
}
