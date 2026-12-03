package com.railcab.reports.generation.etl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.railcab.reports.constants.EnumHelper.EtlTriggerMode;
import com.railcab.reports.constants.EnumHelper.ReportExecutionMode;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.job.ReportJobCommandService;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

class EtlReportTriggerServiceTest {

    private ReportConfigService config;
    private ReportJobCommandService jobs;
    private EtlReportTriggerService service;
    private SystemConfiguration system;
    private ReportSpec spec;

    @BeforeEach
    void setUp() {
        config = mock(ReportConfigService.class);
        jobs = mock(ReportJobCommandService.class);
        service = new EtlReportTriggerService(config, jobs);
        system = new SystemConfiguration();
        system.setActive(true);
        system.setEtlIntegrationEnabled(true);
        system.setEtlTriggerMode(EtlTriggerMode.CALLBACK);
        system.setEtlCallbackToken("tok");
        spec = new ReportSpec();
        spec.setReportCode("RC");
        spec.setOutputFileName("daily");
        spec.setEtlEnabled(true);
        spec.setTriggerReportOnEtlCompletion(true);
        when(config.fetchSystemConfig("RIDES")).thenReturn(system);
        when(config.loadSpec("RC", 1, "RIDES")).thenReturn(spec);
        when(config.loadSpecFromConfiguration("RIDES", "daily")).thenReturn(spec);
        when(jobs.enqueueReportJob(any())).thenReturn(ResponseEntity.accepted().build());
    }

    private static EtlReportTriggerRequest request() {
        EtlReportTriggerRequest request = new EtlReportTriggerRequest();
        request.setProductName("RIDES");
        request.setReportCode("RC");
        request.setEtlStatus("success");
        request.setEtlJobId("job-1");
        request.setEtlJobName("nightly");
        request.setFromDate(LocalDate.of(2025, 1, 1));
        request.setToDate(LocalDate.of(2025, 1, 2));
        request.setReportFormat(ReportFormatEnum.CSV);
        return request;
    }

    private HttpStatus status(EtlReportTriggerRequest request, String token) {
        ResponseEntity<CommonResponseObject> response = service.triggerAfterEtl(request, token);
        return HttpStatus.valueOf(response.getStatusCode().value());
    }

    @Test
    void anAuthorisedSuccessfulCallbackQueuesARuntimeSpec() {
        ResponseEntity<CommonResponseObject> response = service.triggerAfterEtl(request(), "tok");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        ArgumentCaptor<CommonRequestObject> queued = ArgumentCaptor.forClass(CommonRequestObject.class);
        verify(jobs).enqueueReportJob(queued.capture());
        ReportSpec runtime = (ReportSpec) queued.getValue().getRequestObject();
        assertThat(queued.getValue().getProductName()).isEqualTo("RIDES");
        assertThat(runtime.getReportCode()).isEqualTo("RC");
        assertThat(runtime.getEtlJobId()).isEqualTo("job-1");
        assertThat(runtime.getCustomFromDate()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(runtime.getReportFormat()).isEqualTo(ReportFormatEnum.CSV);
    }

    @Test
    void reportsAreResolvedByCodeVersionOrByOutputFileName() {
        EtlReportTriggerRequest byName = request();
        byName.setReportCode(null);
        byName.setOutputFileName("daily");
        assertThat(status(byName, "tok")).isEqualTo(HttpStatus.ACCEPTED);

        EtlReportTriggerRequest versioned = request();
        versioned.setReportVersion(3);
        when(config.loadSpec("RC", 3, "RIDES")).thenReturn(null);
        assertThat(status(versioned, "tok")).isEqualTo(HttpStatus.NOT_FOUND);

        EtlReportTriggerRequest neither = request();
        neither.setReportCode(" ");
        neither.setOutputFileName(null);
        assertThat(status(neither, "tok")).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void invalidAndNonSuccessCallbacksNeverQueueAJob() {
        assertThat(status(null, "tok")).isEqualTo(HttpStatus.BAD_REQUEST);
        EtlReportTriggerRequest noProduct = request();
        noProduct.setProductName(" ");
        assertThat(status(noProduct, "tok")).isEqualTo(HttpStatus.BAD_REQUEST);

        EtlReportTriggerRequest failed = request();
        failed.setEtlStatus("FAILED");
        ResponseEntity<CommonResponseObject> ignored = service.triggerAfterEtl(failed, "tok");
        assertThat(ignored.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(ignored.getBody().isSuccess()).isFalse();
        failed.setEtlStatus(null);
        assertThat(status(failed, "tok")).isEqualTo(HttpStatus.ACCEPTED);

        verify(jobs, never()).enqueueReportJob(any());
    }

    @Test
    void productConfigurationGatesTheCallback() {
        when(config.fetchSystemConfig("MISSING")).thenReturn(null);
        EtlReportTriggerRequest missing = request();
        missing.setProductName("MISSING");
        assertThat(status(missing, "tok")).isEqualTo(HttpStatus.NOT_FOUND);

        system.setActive(false);
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.NOT_FOUND);
        system.setActive(true);

        system.setEtlIntegrationEnabled(false);
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.FORBIDDEN);
        system.setEtlIntegrationEnabled(null);
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.FORBIDDEN);
        system.setEtlIntegrationEnabled(true);

        system.setEtlTriggerMode(EtlTriggerMode.SCHEDULED);
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.FORBIDDEN);
        system.setEtlTriggerMode(null);
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.ACCEPTED);
        system.setEtlTriggerMode(EtlTriggerMode.CALLBACK);

        assertThat(status(request(), "wrong")).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(status(request(), null)).isEqualTo(HttpStatus.UNAUTHORIZED);
        system.setEtlCallbackToken(" ");
        assertThat(status(request(), null)).isEqualTo(HttpStatus.ACCEPTED);
    }

    @Test
    void reportConfigurationGatesTheCallback() {
        spec.setEtlEnabled(false);
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.FORBIDDEN);
        spec.setEtlEnabled(true);
        spec.setTriggerReportOnEtlCompletion(null);
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.FORBIDDEN);
        spec.setTriggerReportOnEtlCompletion(true);

        spec.setSupportedExecutionModes(List.of(ReportExecutionMode.MANUAL));
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.FORBIDDEN);
        spec.setSupportedExecutionModes(List.of(ReportExecutionMode.ETL));

        spec.setEtlJobName("other-job");
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.FORBIDDEN);
        spec.setEtlJobName("NIGHTLY");
        assertThat(status(request(), "tok")).isEqualTo(HttpStatus.ACCEPTED);
        verify(config, never()).loadSpec(anyString(), anyInt(), org.mockito.ArgumentMatchers.eq("OTHER"));
    }
}
