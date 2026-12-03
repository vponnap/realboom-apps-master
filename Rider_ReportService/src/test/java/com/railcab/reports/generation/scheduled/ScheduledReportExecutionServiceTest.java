package com.railcab.reports.generation.scheduled;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.domain.events.ReportJobLifecycleEventType;
import com.railcab.reports.execution.pipeline.ReportExecutionPipeline;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

class ScheduledReportExecutionServiceTest {

    private ReportsMetadataRepository repository;
    private ReportExecutionPipeline pipeline;
    private ReportConfigService configService;
    private ReportDeliveryService deliveryService;
    private ReportDomainEventPublisher events;
    private ScheduledReportExecutionService service;
    private ReportsMetadata metadata;
    private ReportSpec spec;

    @BeforeEach
    void setUp() {
        repository = mock(ReportsMetadataRepository.class);
        pipeline = mock(ReportExecutionPipeline.class);
        configService = mock(ReportConfigService.class);
        deliveryService = mock(ReportDeliveryService.class);
        events = mock(ReportDomainEventPublisher.class);
        service = new ScheduledReportExecutionService(repository, pipeline, configService, deliveryService, events,
                new ObjectMapper().registerModule(new JavaTimeModule()));
        metadata = new ReportsMetadata();
        metadata.setId("job-1");
        metadata.setProductName("RIDES");
        metadata.setReportCode("RC");
        metadata.setReportVersion(2);
        metadata.setTriggeredBy("USER");
        spec = new ReportSpec();
        spec.setOutputFileName("daily");
        when(repository.findById("job-1")).thenReturn(Optional.of(metadata));
        when(configService.loadSpec("RC", 2, "RIDES")).thenReturn(spec);
        when(configService.fetchSystemConfig("RIDES")).thenReturn(new SystemConfiguration());
        when(configService.loadConfig("RIDES")).thenReturn(new ReportsConfiguration());
    }

    private void pipelineEndsWith(ProcessingStatus status) {
        doAnswer(i -> {
            metadata.setProcessingStatus(status);
            return null;
        }).when(pipeline).executeReport(any(), any(), anyString(), any(), anyBoolean(), any());
    }

    @Test
    void anUnknownJobIsIgnored() {
        service.executeJob("missing");
        verify(pipeline, never()).executeReport(any(), any(), anyString(), any(), anyBoolean(), any());
        verify(events, never()).publishJobLifecycle(any(), any(), any(), any());
    }

    @Test
    void aSuccessfulRunPublishesStartAndCompletion() {
        pipelineEndsWith(ProcessingStatus.SUCCESS);

        service.executeJob("job-1");

        verify(events).publishJobLifecycle(eq(ReportJobLifecycleEventType.JOB_STARTED), eq(metadata), eq("USER"), any());
        verify(events).publishJobLifecycle(eq(ReportJobLifecycleEventType.JOB_COMPLETED), eq(metadata), eq("USER"), any());
        assertThat(metadata.getExecutionEndTime()).isNotNull();
        assertThat(metadata.getTotalExecutionDurationMs()).isNotNull();
        verify(pipeline).executeReport(any(), eq(spec), eq("RIDES"), any(), eq(true), eq(metadata));
    }

    @Test
    void cancelledAndFailedPipelinesPublishTheMatchingEvents() {
        pipelineEndsWith(ProcessingStatus.CANCELLED);
        service.executeJob("job-1");
        verify(events).publishJobLifecycle(eq(ReportJobLifecycleEventType.JOB_CANCELLED), eq(metadata), any(), any());

        metadata.setFailureReason("no data");
        pipelineEndsWith(ProcessingStatus.FAILED);
        service.executeJob("job-1");
        verify(events).publishJobLifecycle(eq(ReportJobLifecycleEventType.JOB_FAILED), eq(metadata), any(), eq("no data"));

        pipelineEndsWith(ProcessingStatus.IN_PROGRESS);
        service.executeJob("job-1");
        verify(events, org.mockito.Mockito.times(3)).publishJobLifecycle(eq(ReportJobLifecycleEventType.JOB_STARTED),
                eq(metadata), any(), any());
    }

    @Test
    void aMissingSpecFailsTheJob() {
        when(configService.loadSpec("RC", 2, "RIDES")).thenReturn(null);

        service.executeJob("job-1");

        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        assertThat(metadata.getFileStatus()).isEqualTo(FileStatusEnum.FAILED);
        verify(events).publishJobLifecycle(eq(ReportJobLifecycleEventType.JOB_FAILED), eq(metadata), any(), anyString());
        verify(pipeline, never()).executeReport(any(), any(), anyString(), any(), anyBoolean(), any());
        verify(repository, org.mockito.Mockito.atLeastOnce()).update(metadata);
    }

    @Test
    void pipelineErrorsAreCaughtKeepingAnExistingFileStatus() {
        metadata.setFileStatus(FileStatusEnum.GENERATED);
        doThrow(new IllegalStateException("boom")).when(pipeline).executeReport(any(), any(), anyString(), any(),
                anyBoolean(), any());

        service.executeJob("job-1");

        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        assertThat(metadata.getFileStatus()).isEqualTo(FileStatusEnum.FAILED);
        assertThat(metadata.getFailureReason()).isEqualTo("boom");
    }

    @Test
    void theStoredExecutionContextIsAppliedToTheSpecBeforeRunning() {
        Map<String, Object> context = new java.util.HashMap<>();
        context.put("reportFrequency", "WEEKLY");
        context.put("reportFormat", "PDF");
        context.put("reportFormats", List.of("PDF", "CSV"));
        context.put("fileStorageChannel", "SFTP");
        context.put("emailSubject", "Hello");
        context.put("emailRecipients", List.of("a@example.com"));
        context.put("emailCcRecipients", List.of("b@example.com"));
        context.put("filtersRequired", true);
        context.put("scheduledFromDate", "2026-01-01");
        context.put("scheduledToDate", "2026-01-31");
        context.put("manualFromDate", "2026-02-01");
        context.put("manualToDate", "2026-02-02");
        context.put("customFromDate", "2026-03-01");
        context.put("customToDate", "2026-03-02");
        context.put("filters", List.of(Map.of("fieldName", "status", "fieldValue", "OK")));
        metadata.setExecutionContext(context);
        pipelineEndsWith(ProcessingStatus.SUCCESS);

        service.executeJob("job-1");

        assertThat(spec.getReportFrequency()).isEqualTo(ReportFrequencyEnum.WEEKLY);
        assertThat(spec.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);
        assertThat(spec.getReportFormats()).containsExactly(ReportFormatEnum.PDF, ReportFormatEnum.CSV);
        assertThat(spec.getFileStorageChannel()).isEqualTo(StorageCategoryEnum.SFTP);
        assertThat(spec.getEmailSubject()).isEqualTo("Hello");
        assertThat(spec.getEmailRecipients()).containsExactly("a@example.com");
        assertThat(spec.getEmailCcRecipients()).containsExactly("b@example.com");
        assertThat(spec.isFiltersRequired()).isTrue();
        assertThat(spec.getSchedules()).hasSize(1);
        assertThat(spec.getSchedules().get(0).getScheduledFromDate()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(spec.getManualToDate()).isEqualTo(LocalDate.of(2026, 2, 2));
        assertThat(spec.getCustomFromDate()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(spec.getFilters()).hasSize(1);
    }

    @Test
    void scheduledDatesReuseTheFirstActiveSchedule() {
        ReportScheduleConfig inactive = new ReportScheduleConfig();
        inactive.setActive(false);
        ReportScheduleConfig active = new ReportScheduleConfig();
        spec.setSchedules(List.of(inactive, active));
        metadata.setExecutionContext(Map.of("scheduledFromDate", "2026-01-01", "scheduledToDate", "2026-01-31"));

        service.executeJob("job-1");

        assertThat(active.getScheduledFromDate()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(inactive.getScheduledFromDate()).isNull();
        assertThat(spec.getSchedules()).hasSize(2);
    }

    @Test
    void anExecutionContextWithOnlyUnrelatedKeysLeavesTheSpecAlone() throws Exception {
        metadata.setExecutionContext(Map.of("somethingElse", 1, "scheduledFromDate", "2026-01-01"));

        service.executeJob("job-1");

        assertThat(spec.getSchedules()).isNull();
        assertThat(spec.getFilters()).isNull();
        verify(deliveryService).sendEmailGeneric(eq("RIDES"), eq("daily"), eq(null), eq(null), eq(false), eq(spec), any());
    }
}
