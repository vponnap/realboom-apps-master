package com.railcab.reports.execution;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.railcab.reports.execution.queue.ReportQueuedJobWorker;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;

class ReportQueuedJobWorkerTest {

	@Test
	void shouldRequeueStaleClaimedJobsWithoutExecutionStartTime() {
		ReportsMetadataRepository reportsMetadataRepository = mock(ReportsMetadataRepository.class);
		ReportGenerationOrchestrator orchestrator = mock(ReportGenerationOrchestrator.class);
		Executor directExecutor = Runnable::run;
		ReportQueuedJobWorker worker = new ReportQueuedJobWorker(reportsMetadataRepository, orchestrator, directExecutor,
				new com.railcab.reports.tenant.TenantSweeper(() -> java.util.List.of("tenant-a")));

		ReflectionTestUtils.setField(worker, "enabled", true);
		ReflectionTestUtils.setField(worker, "staleInProgressTimeoutMs", 7_200_000L);
		ReflectionTestUtils.setField(worker, "maxActiveJobs", 0);

		Instant before = Instant.now().minusMillis(7_200_000L);
		worker.processNextQueuedJob();
		Instant after = Instant.now().minusMillis(7_200_000L);

		ArgumentCaptor<Instant> staleBeforeCaptor = ArgumentCaptor.forClass(Instant.class);
		verify(reportsMetadataRepository).requeueStaleInProgressJobs(staleBeforeCaptor.capture());

		Instant staleBefore = staleBeforeCaptor.getValue();
		assertFalse(staleBefore.isBefore(before));
		assertFalse(staleBefore.isAfter(after));
		// maxActiveJobs=0 means the claim loop never runs this pass.
		verify(reportsMetadataRepository, never()).claimNextQueuedJob(anyInt(), any());
	}
}
