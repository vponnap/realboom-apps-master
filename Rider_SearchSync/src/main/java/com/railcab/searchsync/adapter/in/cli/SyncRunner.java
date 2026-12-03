package com.railcab.searchsync.adapter.in.cli;

import com.railcab.searchsync.adapter.in.batch.BatchConstants;
import com.railcab.searchsync.adapter.in.batch.SyncJobFactory;
import com.railcab.searchsync.application.plan.JobCatalog;
import com.railcab.searchsync.application.plan.JobPlanner;
import com.railcab.searchsync.application.plan.Plan;
import com.railcab.searchsync.application.sync.ExitCodes;
import com.railcab.searchsync.application.sync.RunContext;
import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.metrics.SyncMetrics;
import com.railcab.searchsync.domain.store.RejectedRecordStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.boot.ApplicationArguments;

/**
 * The entry point of a run: parses the arguments, validates each requested job, launches it as a Spring Batch job and
 * turns the outcome into the process exit code (the worst code of the jobs). One concise log line per job carries the run
 * id, which is also the key into the rejected-record table.
 */
public final class SyncRunner {

    private static final Logger LOG = LoggerFactory.getLogger(SyncRunner.class);
    private static final int RUN_ID_LENGTH = 8;

    private final JobCatalog catalog;
    private final JobPlanner planner;
    private final SyncJobFactory jobs;
    private final JobOperator operator;
    private final SyncMetrics metrics;
    private final RejectedRecordStore rejected;
    private final Clock clock;
    private final int retentionDays;

    public SyncRunner(JobCatalog catalog, JobPlanner planner, SyncJobFactory jobs, JobOperator operator,
                      SyncMetrics metrics, RejectedRecordStore rejected, Clock clock, int retentionDays) {
        this.catalog = catalog;
        this.planner = planner;
        this.jobs = jobs;
        this.operator = operator;
        this.metrics = metrics;
        this.rejected = rejected;
        this.clock = clock;
        this.retentionDays = retentionDays;
    }

    /** Runs what the arguments ask for and returns the exit code. */
    public int execute(ApplicationArguments args) {
        LaunchRequest request;
        try {
            request = ArgumentParser.parse(args);
        } catch (InvalidJobException e) {
            LOG.error("invalid arguments: {}", e.getMessage());
            return ExitCodes.INVALID;
        }
        if (request.listJobs()) {
            catalog.names().forEach(name -> LOG.info("job {}", name));
            return ExitCodes.OK;
        }
        int worst = ExitCodes.OK;
        for (String name : request.jobs()) {
            worst = Math.max(worst, runOne(name, request.options()));
        }
        return worst;
    }

    private int runOne(String name, RunOptions requested) {
        // an explicit run key is also the run id, so a restarted run keeps the id under which its rejections were recorded
        String runId = requested.runKey() != null ? requested.runKey() : UUID.randomUUID().toString().substring(0, RUN_ID_LENGTH);
        MDC.put(CliConstants.MDC_RUN, runId);
        MDC.put(CliConstants.MDC_JOB, name);
        Instant started = clock.instant();
        String model = "unknown";
        int code;
        try {
            JobSpec spec = catalog.require(name);
            model = spec.model();
            RunOptions options = requested.runKey() == null
                    ? new RunOptions(requested.mode(), requested.dryRun(), requested.from(), requested.to(), requested.tenant(),
                            requested.confirm(), runId)
                    : requested;
            Plan plan = planner.plan(spec, options);
            LOG.info("starting mode={} dryRun={} tenant={} model={} target={}", options.mode(), options.dryRun(),
                    options.tenant() == null ? "*" : options.tenant(), spec.model(), spec.target().index());
            code = launch(plan, runId);
        } catch (InvalidJobException e) {
            LOG.error("invalid: {}", e.getMessage());
            code = ExitCodes.INVALID;
        } catch (RuntimeException e) {
            LOG.error("failed before the job could start: {}", e.toString(), e);
            code = ExitCodes.of(e);
        }
        Duration took = Duration.between(started, clock.instant());
        metrics.runFinished(name, model, ExitCodes.label(code), took);
        LOG.info("finished result={} exit={} took={}ms", ExitCodes.label(code), code, took.toMillis());
        MDC.remove(CliConstants.MDC_RUN);
        MDC.remove(CliConstants.MDC_JOB);
        return code;
    }

    private int launch(Plan plan, String runId) {
        rejected.purgeOlderThan(clock.instant().minus(Duration.ofDays(retentionDays)));
        RunContext run = new RunContext(runId, plan.job(), plan.options(), clock, metrics, rejected);
        Job job = jobs.build(plan, run);
        JobExecution execution;
        try {
            execution = operator.start(job, parameters(plan));
        } catch (Exception e) {
            LOG.error("the batch job could not be started: {}", e.toString(), e);
            return ExitCodes.FAILED;
        }
        int code = codeOf(execution);
        LOG.info("{} status={} {}", plan.options().mode(), execution.getStatus(), run.summary());
        return code;
    }

    /** The exit code of a finished job execution: the worst code among its failures. */
    static int codeOf(JobExecution execution) {
        if (execution.getStatus() == org.springframework.batch.core.BatchStatus.COMPLETED) {
            return ExitCodes.OK;
        }
        int code = ExitCodes.FAILED;
        for (Throwable failure : execution.getAllFailureExceptions()) {
            LOG.error("step failure: {}", failure.toString());
            code = Math.max(code, ExitCodes.of(failure));
        }
        return code;
    }

    private static JobParameters parameters(Plan plan) {
        RunOptions options = plan.options();
        return new JobParametersBuilder()
                .addString(BatchConstants.PARAM_MODE, options.mode().name())
                .addString(BatchConstants.PARAM_RUN_KEY, options.runKey())
                .addString(BatchConstants.PARAM_DRY_RUN, String.valueOf(options.dryRun()))
                .addString(BatchConstants.PARAM_FROM, options.from() == null ? "" : options.from().toString())
                .addString(BatchConstants.PARAM_TO, options.to() == null ? "" : options.to().toString())
                .addString(BatchConstants.PARAM_TENANT, options.tenant() == null ? "" : options.tenant())
                .toJobParameters();
    }
}
