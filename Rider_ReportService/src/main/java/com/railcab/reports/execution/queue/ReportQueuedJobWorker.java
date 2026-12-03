package com.railcab.reports.execution.queue;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;
import com.railcab.reports.tenant.TenantSweeper;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class ReportQueuedJobWorker {

	private static final int CLAIM_SCAN_LIMIT = 25;

	private final ReportsMetadataRepository reportsMetadataRepository;
	private final ReportGenerationOrchestrator reportGenerationOrchestrator;
	private final Executor reportSchedulerExecutor;
	private final TenantSweeper tenantSweeper;
	private final AtomicBoolean polling = new AtomicBoolean(false);
	private final AtomicInteger activeJobs = new AtomicInteger(0);

	@Value("${report.queue.worker.enabled:true}")
	private boolean enabled;

	@Value("${report.queue.worker.stale-in-progress-timeout-ms:7200000}")
	private long staleInProgressTimeoutMs;

	@Value("${report.queue.worker.max-active-jobs:2}")
	private int maxActiveJobs;

	@Value("${report.queue.worker.max-active-csv-jobs:2}")
	private int maxActiveCsvJobs;

	@Value("${report.queue.worker.max-active-xlsx-jobs:1}")
	private int maxActiveXlsxJobs;

	@Value("${report.queue.worker.max-active-pdf-jobs:1}")
	private int maxActivePdfJobs;

	public ReportQueuedJobWorker(ReportsMetadataRepository reportsMetadataRepository,
			ReportGenerationOrchestrator reportGenerationOrchestrator,
			@Qualifier("reportSchedulerExecutor") Executor reportSchedulerExecutor, TenantSweeper tenantSweeper) {
		this.tenantSweeper = tenantSweeper;
		this.reportsMetadataRepository = reportsMetadataRepository;
		this.reportGenerationOrchestrator = reportGenerationOrchestrator;
		this.reportSchedulerExecutor = reportSchedulerExecutor;
	}

	@Scheduled(fixedDelayString = "${report.queue.worker.fixed-delay-ms:5000}")
	public void processNextQueuedJob() {
		if (!enabled || !polling.compareAndSet(false, true)) {
			return;
		}
		try {
			// The queue holds the jobs of every organization: each one is drained with its own organization bound, so
			// repository calls stay narrowed to it. The per-pod activeJobs cap is shared by all organizations.
			tenantSweeper.forEachTenant(tenantId -> {
				requeueStaleInProgressJobs();
				drainQueue();
			});
		} catch (Exception e) {
			log.error("Queued report worker failed", e);
		} finally {
			polling.set(false);
		}
	}

	private void drainQueue() {
		while (activeJobs.get() < maxActiveJobs) {
			ReportsMetadata job = claimNextQueuedJob();
			if (job == null) {
				return;
			}
			submitClaimedJob(job);
		}
	}

	private void submitClaimedJob(ReportsMetadata job) {
		activeJobs.incrementAndGet();
		log.info("Claimed queued report job | metadataId={} | product={} | reportCode={} | activeJobs={}/{}",
				job.getId(), job.getProductName(), job.getReportCode(), activeJobs.get(), maxActiveJobs);
		try {
			CompletableFuture.runAsync(() -> reportGenerationOrchestrator.executeJob(job.getId()), reportSchedulerExecutor)
					.whenComplete((ignored, throwable) -> {
						if (throwable != null) {
							log.error("Queued report job execution failed | metadataId={}", job.getId(), throwable);
						}
						activeJobs.decrementAndGet();
					});
		} catch (RejectedExecutionException e) {
			activeJobs.decrementAndGet();
			requeueClaimedJob(job.getId());
			throw e;
		}
	}

	private void requeueStaleInProgressJobs() {
		if (staleInProgressTimeoutMs <= 0) {
			return;
		}
		Instant staleBefore = Instant.now().minusMillis(staleInProgressTimeoutMs);
		reportsMetadataRepository.requeueStaleInProgressJobs(staleBefore);
	}

	private ReportsMetadata claimNextQueuedJob() {
		return reportsMetadataRepository.claimNextQueuedJob(CLAIM_SCAN_LIMIT, candidate -> {
			if (hasActiveSameReport(candidate)) {
				log.debug("Skipping queued report because same report is already running | metadataId={} | product={} | reportCode={}",
						candidate.getId(), candidate.getProductName(), candidate.getReportCode());
				return false;
			}
			if (hasReachedFormatLimit(candidate)) {
				log.debug("Skipping queued report because format active limit reached | metadataId={} | format={}",
						candidate.getId(), candidate.getReportFormat());
				return false;
			}
			return true;
		}).orElse(null);
	}

	private boolean hasActiveSameReport(ReportsMetadata queuedJob) {
		return reportsMetadataRepository.existsActiveInProgressByProductAndReportCode(queuedJob.getProductName(),
				queuedJob.getReportCode());
	}

	private boolean hasReachedFormatLimit(ReportsMetadata queuedJob) {
		ReportFormatEnum format = queuedJob.getReportFormat();
		int limit = maxActiveJobsForFormat(format);
		if (format == null || limit <= 0) {
			return false;
		}
		return reportsMetadataRepository.countInProgressByFormat(format) >= limit;
	}

	private int maxActiveJobsForFormat(ReportFormatEnum format) {
		if (format == null) {
			return maxActiveJobs;
		}
		return switch (format) {
			case CSV -> maxActiveCsvJobs;
			case XLSX -> maxActiveXlsxJobs;
			case PDF -> maxActivePdfJobs;
		};
	}

	private void requeueClaimedJob(String metadataId) {
		reportsMetadataRepository.requeueInProgressById(metadataId);
	}
}
