package com.railcab.reports.generation.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;

class ReportMetadataServiceImplTest {

	private final ReportsMetadataRepository reportsMetadataRepository = mock(ReportsMetadataRepository.class);
	private final ReportsConfigurationRepository reportsConfigurationRepository = mock(ReportsConfigurationRepository.class);
	private final ReportMetadataServiceImpl service =
			new ReportMetadataServiceImpl(reportsMetadataRepository, reportsConfigurationRepository);

	@Test
	void persistExecutionShouldPopulateTimingFields() {
		ReportsMetadata metadata = new ReportsMetadata();
		ReportExecutionTracker tracker = mock(ReportExecutionTracker.class);
		ReportExecutionStep step = new ReportExecutionStep();
		when(tracker.getSteps()).thenReturn(List.of(step));
		Instant pipelineStart = Instant.now().minusSeconds(5);

		service.persistExecution(metadata, tracker, pipelineStart);

		assertEquals(pipelineStart, metadata.getExecutionStartTime());
		assertNotNull(metadata.getExecutionEndTime());
		assertNotNull(metadata.getTotalExecutionDurationMs());
		verify(reportsMetadataRepository).update(metadata);
	}
}
