package com.railcab.reports.generation.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.MerchantSelectionType;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.manual.queue.MerchantReportJobService;
import com.railcab.reports.generation.manual.queue.MerchantReportQueueResult;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.testsupport.TestAuth;

class ReportJobServiceImplFlowTest {

    private ReportsMetadataRepository repository;
    private ReportGenerationOrchestrator orchestrator;
    private ReportConfigService configService;
    private MerchantReportJobService merchantService;
    private ArchivalLookupService archival;
    private ReportJobServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ReportsMetadataRepository.class);
        orchestrator = mock(ReportGenerationOrchestrator.class);
        configService = mock(ReportConfigService.class);
        merchantService = mock(MerchantReportJobService.class);
        archival = mock(ArchivalLookupService.class);
        service = new ReportJobServiceImpl(repository, new ObjectMapper().registerModule(new JavaTimeModule()), orchestrator,
                configService, merchantService, archival);
        when(repository.save(any(ReportsMetadata.class))).thenAnswer(i -> {
            ReportsMetadata m = i.getArgument(0);
            m.setId("job-1");
            return m;
        });
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    private static CommonRequestObject request(String product, Object payload) {
        CommonRequestObject r = new CommonRequestObject();
        r.setProductName(product);
        r.setRequestObject(payload);
        return r;
    }

    private static ReportSpec configured(String code, int version) {
        ReportSpec s = new ReportSpec();
        s.setReportCode(code);
        s.setVersion(version);
        s.setOutputFileName("daily");
        s.setReportFormat(ReportFormatEnum.CSV);
        s.setTemplateCode("T1");
        s.setTemplateVersion(2);
        return s;
    }

    private static CommonResponseObject body(ResponseEntity<?> response) {
        return (CommonResponseObject) response.getBody();
    }

    // ------------------------------------------------------------------ enqueue

    @Test
    void invalidEnqueueRequestsAreRejected() {
        assertThat(service.enqueueReportJob(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.enqueueReportJob(request("P", null)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.enqueueReportJob(request(" ", Map.of("reportCode", "RC"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(repository, never()).save(any());
    }

    @Test
    void aRequestThatMatchesNoConfiguredReportIsRejected() {
        assertThat(service.enqueueReportJob(request("P", Map.of("note", "x"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        when(configService.loadSpecFromConfiguration("P", "unknown")).thenReturn(null);
        assertThat(service.enqueueReportJob(request("P", Map.of("outputFileName", "unknown"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        when(configService.loadSpec("MISSING", 1, "P")).thenReturn(null);
        assertThat(service.enqueueReportJob(request("P", Map.of("reportCode", "MISSING", "version", 1))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void identityMissingFromTheConfiguredSpecIsTakenFromTheRequest() {
        ReportSpec noCode = new ReportSpec();
        when(configService.loadSpec("RC", 1, "P")).thenReturn(noCode);

        ResponseEntity<CommonResponseObject> response = service
                .enqueueReportJob(request("P", Map.of("reportCode", "RC", "version", 1)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(noCode.getReportCode()).isEqualTo("RC");
        assertThat(noCode.getVersion()).isEqualTo(1);
    }

    @Test
    void aConfiguredReportIsQueuedWithTheRuntimeContextOfTheRequest() {
        when(configService.loadSpec("RC", 3, "P")).thenReturn(configured("RC", 3));
        Map<String, Object> payload = Map.of("reportCode", "RC", "version", 3, "reportFormat", "PDF",
                "fileStorageChannel", "SFTP", "customFromDate", "2026-01-01", "customToDate", "2026-01-31",
                "emailSubject", "Hi", "emailRecipients", List.of("a@example.com"), "etlJobId", "job-9");

        ResponseEntity<CommonResponseObject> response = service.enqueueReportJob(request("P", payload));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat((Map<String, Object>) body(response).getResponseObject()).containsEntry("jobId", "job-1");
        ArgumentCaptor<ReportsMetadata> saved = ArgumentCaptor.forClass(ReportsMetadata.class);
        verify(repository).save(saved.capture());
        ReportsMetadata m = saved.getValue();
        assertThat(m.getProcessingStatus()).isEqualTo(ProcessingStatus.QUEUED);
        assertThat(m.getDeliveryStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(m.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);
        assertThat(m.getReportCode()).isEqualTo("RC");
        assertThat(m.getReportVersion()).isEqualTo(3);
        assertThat(m.getTemplateCode()).isEqualTo("T1");
        assertThat(m.getTriggeredBy()).isEqualTo("USER");
        assertThat(m.getExecutionContext()).containsEntry("etlJobId", "job-9").containsEntry("etlTriggered", true)
                .containsEntry("customFromDate", LocalDate.of(2026, 1, 1)).containsKey("emailRecipients");
    }

    @Test
    void theOutputFileNameResolvesTheReportAndMissingIdentityIsFilledFromTheRequest() {
        ReportSpec bare = new ReportSpec();
        bare.setOutputFileName("daily");
        when(configService.loadSpecFromConfiguration("P", "daily")).thenReturn(bare);

        ResponseEntity<CommonResponseObject> byName = service.enqueueReportJob(
                request("P", Map.of("outputFileName", "daily", "reportCode", "RC9")));

        assertThat(byName.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(bare.getReportCode()).isEqualTo("RC9");
        assertThat(bare.getVersion()).isNotNull();

        ReportSpec withoutCode = new ReportSpec();
        withoutCode.setOutputFileName("weekly");
        when(configService.loadSpecFromConfiguration("P", "weekly")).thenReturn(withoutCode);
        assertThat(service.enqueueReportJob(request("P", Map.of("outputFileName", "weekly"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void merchantSpecificReportsAreQueuedPerMerchant() {
        TestAuth.login("admin-1", "org-a");
        ReportSpec spec = configured("RC", 1);
        when(configService.loadSpec("RC", 1, "P")).thenReturn(spec);
        when(merchantService.enqueueAllMerchants(any(), any(), eq("admin-1")))
                .thenReturn(new MerchantReportQueueResult("batch-1", 10, 4, "IN_PROGRESS"));
        when(merchantService.enqueueSelectedMerchants(any(), any(), any(), eq("admin-1")))
                .thenReturn(new MerchantReportQueueResult("batch-2", 2, 2, "QUEUED"));

        ResponseEntity<CommonResponseObject> all = service.enqueueReportJob(
                request("P", Map.of("reportCode", "RC", "version", 1, "merchantSpecific", true)));
        assertThat((Map<String, Object>) body(all).getResponseObject()).containsEntry("batchId", "batch-1")
                .containsEntry("queuedMerchants", 4);
        assertThat(spec.getMerchantSelectionType()).isEqualTo(MerchantSelectionType.ALL);

        ResponseEntity<CommonResponseObject> selected = service.enqueueReportJob(request("P", Map.of("reportCode", "RC",
                "version", 1, "merchantSpecific", true, "merchantSelectionType", "SPECIFIC", "merchantIds",
                List.of("m1", "m2"))));
        assertThat((Map<String, Object>) body(selected).getResponseObject()).containsEntry("batchId", "batch-2");
        verify(merchantService).enqueueSelectedMerchants(any(), eq(spec), eq(List.of("m1", "m2")), eq("admin-1"));
        verify(repository, never()).save(any());
    }

    @Test
    void merchantSelectionWithoutIdsQueuesNothingSpecific() {
        ReportSpec spec = configured("RC", 1);
        spec.setMerchantSpecific(true);
        spec.setMerchantSelectionType(MerchantSelectionType.SPECIFIC);
        when(configService.loadSpec("RC", 1, "P")).thenReturn(spec);
        when(merchantService.enqueueSelectedMerchants(any(), any(), any(), anyString()))
                .thenReturn(new MerchantReportQueueResult("b", 0, 0, "QUEUED"));

        service.enqueueReportJob(request("P", Map.of("reportCode", "RC", "version", 1)));

        verify(merchantService).enqueueSelectedMerchants(any(), eq(spec), eq(List.of()), anyString());
    }

    // ------------------------------------------------------------------ lookups

    @Test
    void jobIdsAreAcceptedFromEveryDocumentedPlace() {
        ReportsMetadata job = new ReportsMetadata();
        job.setId("job-1");
        job.setProcessingStatus(ProcessingStatus.IN_PROGRESS);
        when(repository.findById(anyString())).thenReturn(Optional.empty());
        when(repository.findById("job-1")).thenReturn(Optional.of(job));
        String hex = new ObjectId().toHexString();
        when(repository.findById(hex)).thenReturn(Optional.of(job));

        CommonRequestObject topLevel = new CommonRequestObject();
        topLevel.setJobId("job-1");
        CommonRequestObject metadataId = new CommonRequestObject();
        metadataId.setMetadataId("job-1");
        CommonRequestObject id = new CommonRequestObject();
        id.setId("job-1");

        for (CommonRequestObject req : List.of(topLevel, metadataId, id, request("P", "job-1"),
                request("P", Map.of("jobId", "job-1")), request("P", Map.of("metadataId", "job-1")),
                request("P", Map.of("_id", "job-1")), request("P", Map.of("id", "job-1")),
                request("P", Map.of("_id", Map.of("$oid", hex))))) {
            assertThat(service.getById(req).getStatusCode()).isEqualTo(HttpStatus.OK);
        }
    }

    @Test
    void unknownOrMissingJobsAreNotFound() {
        when(repository.findById(anyString())).thenReturn(Optional.empty());
        when(archival.findByIdWithFallback(anyString(), anyString(), eq(ReportsMetadata.class))).thenReturn(null);

        assertThat(service.getById(null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.getById(request("P", null)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.getById(request("P", Map.of("other", "x"))).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.getById(request("P", Map.of("_id", Map.of("nested", "x")))).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.getReportJobStatus(request("P", "missing")).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.cancelReportJob(request("P", "missing")).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.requeueReportJob(request("P", "missing")).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.download("missing").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.download(" ").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void jobStatusExposesProgress() {
        ReportsMetadata job = new ReportsMetadata();
        job.setId("job-1");
        job.setProcessingStatus(ProcessingStatus.FAILED);
        job.setFailureReason("boom");
        when(repository.findById("job-1")).thenReturn(Optional.of(job));

        ResponseEntity<?> response = service.getReportJobStatus(request("P", "job-1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((Map<String, Object>) body(response).getResponseObject()).containsEntry("failureReason", "boom")
                .containsEntry("status", ProcessingStatus.FAILED);
    }

    // ------------------------------------------------------------------ cancel, requeue, download

    @Test
    void finishedJobsCannotBeCancelledButRunningOnesCan() {
        ReportsMetadata done = new ReportsMetadata();
        done.setId("done");
        done.setProcessingStatus(ProcessingStatus.SUCCESS);
        ReportsMetadata generated = new ReportsMetadata();
        generated.setId("gen");
        generated.setProcessingStatus(ProcessingStatus.GENERATED);
        ReportsMetadata running = new ReportsMetadata();
        running.setId("run");
        running.setProcessingStatus(ProcessingStatus.IN_PROGRESS);
        when(repository.findById("done")).thenReturn(Optional.of(done));
        when(repository.findById("gen")).thenReturn(Optional.of(generated));
        when(repository.findById("run")).thenReturn(Optional.of(running));

        assertThat(service.cancelReportJob(request("P", "done")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.cancelReportJob(request("P", "gen")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.cancelReportJob(request("P", "run")).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(running.getCancellationRequested()).isTrue();
        assertThat(running.getProcessingStatus()).isEqualTo(ProcessingStatus.CANCELLED);
        verify(repository).update(running);
    }

    @Test
    void requeueingResetsTheJob() {
        ReportsMetadata failed = new ReportsMetadata();
        failed.setId("job-1");
        failed.setProcessingStatus(ProcessingStatus.FAILED);
        failed.setFailureReason("boom");
        failed.setFailureCode("X");
        failed.setTotalExecutionDurationMs(5L);
        when(repository.findById("job-1")).thenReturn(Optional.of(failed));

        ResponseEntity<?> response = service.requeueReportJob(request("P", "job-1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(failed.getProcessingStatus()).isEqualTo(ProcessingStatus.QUEUED);
        assertThat(failed.getFailureReason()).isNull();
        assertThat(failed.getTotalExecutionDurationMs()).isNull();
        verify(repository).update(failed);
    }

    @Test
    void downloadsAreDelegatedToTheOrchestratorWithTheStoredMetadata() {
        ReportsMetadata job = new ReportsMetadata();
        job.setId("job-1");
        job.setProductName("P");
        when(repository.findById("job-1")).thenReturn(Optional.of(job));
        doReturn(ResponseEntity.ok("file")).when(orchestrator).downloadReport(any());

        ResponseEntity<?> response = service.download("job-1");

        assertThat(response.getBody()).isEqualTo("file");
        ArgumentCaptor<CommonRequestObject> sent = ArgumentCaptor.forClass(CommonRequestObject.class);
        verify(orchestrator).downloadReport(sent.capture());
        assertThat(sent.getValue().getProductName()).isEqualTo("P");
        assertThat(sent.getValue().getRequestObject()).isSameAs(job);
    }

    @Test
    void archivedJobsAreFoundThroughTheArchive() {
        ReportsMetadata archived = new ReportsMetadata();
        archived.setId("old");
        when(repository.findById("old")).thenReturn(Optional.empty());
        when(archival.findByIdWithFallback(anyString(), eq("old"), eq(ReportsMetadata.class))).thenReturn(archived);

        assertThat(service.getById(request("P", "old")).getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
