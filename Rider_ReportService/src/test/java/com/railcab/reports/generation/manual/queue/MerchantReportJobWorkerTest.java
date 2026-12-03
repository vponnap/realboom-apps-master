package com.railcab.reports.generation.manual.queue;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.generation.manual.ManualReportExecutionService;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportBatchRepository;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportJobRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

class MerchantReportJobWorkerTest {

	@Test
	void completedMerchantJobShouldPersistLifecycleTiming() {
		MerchantReportJobRepository jobRepository = mock(MerchantReportJobRepository.class);
		MerchantReportBatchRepository batchRepository = mock(MerchantReportBatchRepository.class);
		ManualReportExecutionService manualReportExecutionService = mock(ManualReportExecutionService.class);
		Executor directExecutor = Runnable::run;
		MerchantReportJobWorker worker = new MerchantReportJobWorker(
				jobRepository, batchRepository, manualReportExecutionService, directExecutor,
				new com.railcab.reports.tenant.TenantSweeper(() -> java.util.List.of("tenant-a")));
		ReflectionTestUtils.setField(worker, "enabled", true);
		ReflectionTestUtils.setField(worker, "maxActiveJobs", 1);

		MerchantReportJob job = new MerchantReportJob();
		job.setId("job-1");
		job.setBatchId("batch-1");
		job.setMerchantId("merchant-1");
		Instant queuedAt = Instant.now().minusSeconds(2);
		Instant startedAt = Instant.now().minusMillis(25);
		job.setQueuedAt(queuedAt);
		job.setStartedAt(startedAt);
		job.setAttemptCount(1);
		when(jobRepository.claimNextQueuedJob())
				.thenReturn(Optional.of(job))
				.thenReturn(Optional.empty());

		MerchantReportBatch batch = new MerchantReportBatch();
		batch.setId("batch-1");
		batch.setRequest(new CommonRequestObject());
		batch.setReportSpec(new ReportSpec());
		batch.setUsername("user-1");
		when(batchRepository.findById("batch-1")).thenReturn(Optional.of(batch));
		when(batchRepository.existsByIdAndStatus(eq("batch-1"), any(ProcessingStatus.class))).thenReturn(false);

		worker.processQueuedMerchantJobs();

		verify(manualReportExecutionService).executeMerchantReportJob(
				eq(batch.getRequest()), eq(batch.getReportSpec()), eq("user-1"), eq("merchant-1"), eq("batch-1"),
				eq(queuedAt), eq(startedAt), eq(1));

		verify(jobRepository).markCompleted(eq("job-1"), any(Instant.class), anyLong(), any());
	}
}
