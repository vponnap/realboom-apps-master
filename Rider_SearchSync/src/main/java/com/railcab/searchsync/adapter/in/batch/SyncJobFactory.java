package com.railcab.searchsync.adapter.in.batch;

import com.railcab.searchsync.application.mapping.DocumentFactory;
import com.railcab.searchsync.application.plan.Plan;
import com.railcab.searchsync.application.sync.ActionFactory;
import com.railcab.searchsync.application.sync.BoundedBulkSender;
import com.railcab.searchsync.application.sync.FinishService;
import com.railcab.searchsync.application.sync.ParityService;
import com.railcab.searchsync.application.sync.ReconcileService;
import com.railcab.searchsync.application.sync.Retries;
import com.railcab.searchsync.application.sync.RunContext;
import com.railcab.searchsync.application.sync.TargetPreparer;
import com.railcab.searchsync.domain.error.InvalidRecordException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.job.Tuning;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceRecord;
import java.time.Instant;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.builder.SimpleJobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Assembles the Spring Batch job of a plan (the reference module's prepare, read, validate shape):
 *
 * <pre>
 *   FULL / INCREMENTAL / DATE_RANGE : prepareTarget -> [readArchive] -> readActive -> validate
 *   RECONCILE                       : prepareTarget -> reconcile
 *   PARITY                          : prepareTarget -> parity
 * </pre>
 *
 * Steps use a resource-less transaction manager: nothing in a step touches a business database transactionally, and no
 * metadata transaction is held open across an HTTP call or a source read. The job repository records step state in its
 * own transactions, which is what makes a restart resume at the last committed cursor.
 */
public final class SyncJobFactory {

    private final JobRepository repository;
    private final PlatformTransactionManager stepTransactions;
    private final SyncServices services;

    public SyncJobFactory(JobRepository repository, PlatformTransactionManager stepTransactions, SyncServices services) {
        this.repository = repository;
        this.stepTransactions = stepTransactions;
        this.services = services;
    }

    /** Builds the job for a plan; all state of the run lives in {@code run}. */
    public Job build(Plan plan, RunContext run) {
        SimpleJobBuilder job = new JobBuilder(BatchConstants.JOB_PREFIX + plan.job().name(), repository)
                .start(tasklet(BatchConstants.STEP_PREPARE, () -> new TargetPreparer(services.gateway(), services.watermarks(),
                        services.settings()).prepare(plan, run)));
        SyncMode mode = plan.options().mode();
        if (mode.writesDocuments()) {
            if (plan.job().source().hasArchive()) {
                job.next(readStep(BatchConstants.STEP_READ_ARCHIVE, plan, run, plan.job().source().asArchive()));
            }
            job.next(readStep(BatchConstants.STEP_READ_ACTIVE, plan, run, plan.job().source()));
            job.next(tasklet(BatchConstants.STEP_VALIDATE, () -> new FinishService(services.gateway(), services.watermarks(), services.rejected())
                    .finish(plan, run)));
        } else if (mode == SyncMode.RECONCILE) {
            job.next(tasklet(BatchConstants.STEP_RECONCILE, () -> new ReconcileService(services.gateway(), services.settings(),
                    services.sleeper()).run(plan, run)));
        } else {
            job.next(tasklet(BatchConstants.STEP_PARITY, () -> new ParityService(services.gateway(), services.settings(),
                    new DocumentFactory(services.mapper(), services.clock())).run(plan, run)));
        }
        return job.build();
    }

    private Step tasklet(String name, Runnable action) {
        Tasklet tasklet = (contribution, context) -> {
            action.run();
            return RepeatStatus.FINISHED;
        };
        return new StepBuilder(name, repository).tasklet(tasklet, stepTransactions).build();
    }

    private Step readStep(String name, Plan plan, RunContext run, SourceSpec source) {
        JobSpec job = plan.job();
        Tuning tuning = job.tuning();
        String index = job.target().index();
        SourceItemReader reader = new SourceItemReader(plan.source(), source, () -> request(plan), run);
        DocumentProcessor processor = new DocumentProcessor(new DocumentFactory(services.mapper(), services.clock()),
                new ActionFactory(services.serializer(), job, index), run);
        BulkItemWriter writer = new BulkItemWriter(
                new BoundedBulkSender(services.gateway(), Retries.of(tuning), services.sleeper(), run, index), run);
        return new StepBuilder(name, repository).<SourceRecord, BulkAction>chunk(tuning.chunkSize())
                .reader(reader).processor(processor).writer(writer).stream(reader)
                .transactionManager(stepTransactions)
                .faultTolerant().skip(InvalidRecordException.class).skipLimit(tuning.skipLimit())
                .skipListener(new RejectingSkipListener(run))
                .build();
    }

    private ReadRequest request(Plan plan) {
        SyncMode mode = plan.options().mode();
        boolean byUpdated = mode.readsByUpdatedAt();
        Instant from = new TargetPreparer(services.gateway(), services.watermarks(), services.settings()).readFrom(plan);
        return new ReadRequest(byUpdated ? from : null, mode == SyncMode.DATE_RANGE ? plan.options().to() : null,
                byUpdated, plan.options().tenant(), null, plan.job().tuning().fetchSize());
    }
}
