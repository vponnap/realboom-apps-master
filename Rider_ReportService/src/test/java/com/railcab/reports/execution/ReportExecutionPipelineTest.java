package com.railcab.reports.execution;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.execution.failure.ReportFailureResolutionChain;
import com.railcab.reports.execution.pipeline.ReportExecutionLimiter;
import com.railcab.reports.execution.pipeline.ReportExecutionPipeline;
import com.railcab.reports.execution.queue.ReportLockService;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.data.ReportDataService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.writer.ReportFileGenerator;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import com.railcab.reports.util.report.ReportCronEvaluator;
import com.railcab.reports.util.report.ReportFileNameBuilder;

class ReportExecutionPipelineTest {

	@Test
	void shouldStopExecutionWhenRowCountValidationFails() throws Exception {
		ReportExecutionLimiter limiter = mock(ReportExecutionLimiter.class);
		ReportLockService lockService = mock(ReportLockService.class);
		ReportConfigService configService = mock(ReportConfigService.class);
		ReportDataService dataService = mock(ReportDataService.class);
		ReportFileGenerator fileGenerator = mock(ReportFileGenerator.class);
		ReportDeliveryService deliveryService = mock(ReportDeliveryService.class);
		ReportMetadataService metadataService = mock(ReportMetadataService.class);
		ReportFileNameBuilder fileNameBuilder = mock(ReportFileNameBuilder.class);
		ReportCronEvaluator cronEvaluator = mock(ReportCronEvaluator.class);
		ReportDomainEventPublisher domainEventPublisher = mock(ReportDomainEventPublisher.class);
		ReportFailureResolutionChain failureResolutionChain = mock(ReportFailureResolutionChain.class);

		Executor directExecutor = Runnable::run;

		ReportExecutionPipeline pipeline = new ReportExecutionPipeline(limiter, lockService, configService, dataService,
				fileGenerator, deliveryService, metadataService, fileNameBuilder, cronEvaluator, directExecutor,
				directExecutor, directExecutor, domainEventPublisher, failureResolutionChain);

		ReportsConfiguration reportsConfiguration = new ReportsConfiguration();
		reportsConfiguration.setProductName("PRODUCT_1");

		ReportSpec spec = new ReportSpec();
		spec.setOutputFileName("daily-report");
		spec.setReportCode("R001");
		spec.setVersion(1);
		spec.setActive(true);
		spec.setReportFormat(EnumHelper.ReportFormatEnum.PDF);

		ReportsMetadata metadata = new ReportsMetadata();
		metadata.setExecutionStartTime(Instant.now());

		SystemConfiguration systemConfiguration = new SystemConfiguration();
		systemConfiguration.setProductName("PRODUCT_1");
		systemConfiguration.setActive(true);

		when(configService.fetchSystemConfig("PRODUCT_1")).thenReturn(systemConfiguration);
		when(fileNameBuilder.buildReportFileName(spec, "PRODUCT_1")).thenReturn("daily-report.pdf");
		when(limiter.tryAcquire("PRODUCT_1", "R001")).thenReturn(true);
		when(dataService.rowDataValidation(systemConfiguration, spec,null))
				.thenReturn(CommonResponseObject.buildResponse(false, "row limit exceeded", null, 409, Instant.now()));

		pipeline.executeReport(reportsConfiguration, spec, "PRODUCT_1", LocalDateTime.now(), true, metadata);

		verify(metadataService).persistExecution(any(ReportsMetadata.class), any(ReportExecutionTracker.class),
				any(Instant.class));
		verify(fileGenerator, never()).generateReportSync(any(), any(), any(), anyString(), any(), anyString());
		verify(deliveryService, never()).sendToCommunicationChannelSync(anyString(), anyString(), anyString(), any(),
				any(), any());
		verify(limiter).release("PRODUCT_1", "R001");
	}
}
