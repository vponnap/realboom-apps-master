package com.railcab.reports.generation.preview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.data.ReportDataService;
import com.railcab.reports.generation.dto.InMemoryReportResult;
import com.railcab.reports.generation.exception.ReportsExecutionException;
import com.railcab.reports.generation.writer.ReportFileGenerator;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.util.report.UnifiedDataIterator;

class ReportPreviewServiceTest {

    private static final Executor DIRECT = Runnable::run;

    private ReportConfigService config;
    private ReportDataService data;
    private ReportFileGenerator generator;
    private ReportAccessScopeService access;
    private ReportPreviewService service;
    private UnifiedDataIterator iterator;

    @BeforeEach
    void setUp() throws Exception {
        config = mock(ReportConfigService.class);
        data = mock(ReportDataService.class);
        generator = mock(ReportFileGenerator.class);
        access = mock(ReportAccessScopeService.class);
        iterator = mock(UnifiedDataIterator.class);
        service = new ReportPreviewService(new ObjectMapper().findAndRegisterModules(), config, data, generator, DIRECT,
                DIRECT, access);
        when(config.fetchSystemConfig("RIDES")).thenReturn(new SystemConfiguration());
        when(access.canAccess(any(ReportSpec.class))).thenReturn(true);
        when(data.fetchReportData(any(), any(), any())).thenReturn(iterator);
        when(iterator.hasData()).thenReturn(true);
    }

    private static CommonRequestObject request(ReportFormatEnum format) {
        ReportSpec spec = new ReportSpec();
        spec.setOutputFileName("daily");
        spec.setReportFormat(format);
        CommonRequestObject req = CommonRequestObject.buildRequest(true, null, spec);
        req.setProductName("RIDES");
        return req;
    }

    @Test
    void previewReturnsTheGeneratedFileWithMatchingContentType() throws Exception {
        for (ReportFormatEnum format : ReportFormatEnum.values()) {
            when(generator.generatePreviewReportInMemory(any(), any(), any(), anyString(), any()))
                    .thenReturn(new InMemoryReportResult("f", format, new byte[] { 1, 2 }, 1, 1, 1.0));

            ResponseEntity<?> response = service.triggerPreviewReport(request(format));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            MediaType type = response.getHeaders().getContentType();
            if (format == ReportFormatEnum.PDF) {
                assertThat(type).isEqualTo(MediaType.APPLICATION_PDF);
            } else if (format == ReportFormatEnum.CSV) {
                assertThat(type.toString()).contains("csv");
            } else {
                assertThat(type.toString()).contains("spreadsheet");
            }
            assertThat(response.getHeaders().getContentDisposition().getFilename()).startsWith("daily");
        }
    }

    @Test
    void invalidRequestsAreRejectedBeforeAnyWork() {
        assertThat(service.triggerPreviewReport(CommonRequestObject.buildRequest(true, null, null)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        CommonRequestObject noName = CommonRequestObject.buildRequest(true, null, new ReportSpec());
        noName.setProductName("RIDES");
        assertThat(service.triggerPreviewReport(noName).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        when(config.fetchSystemConfig("RIDES")).thenReturn(null);
        ResponseEntity<?> missingConfig = service.triggerPreviewReport(request(ReportFormatEnum.CSV));
        assertThat(missingConfig.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(((CommonResponseObject) missingConfig.getBody()).isSuccess()).isFalse();
    }

    @Test
    void previewsOfReportsTheCallerCannotAccessFailClosed() throws Exception {
        when(config.loadSpecFromConfiguration("RIDES", "daily")).thenReturn(new ReportSpec());
        when(access.canAccess(any(ReportSpec.class))).thenReturn(false);

        ResponseEntity<?> response = service.triggerPreviewReport(request(ReportFormatEnum.CSV));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        verify(data, org.mockito.Mockito.never()).fetchReportData(any(), any(), any());
    }

    @Test
    void emptyDataSourcesProduceANoRecordsAnswer() throws Exception {
        when(iterator.hasData()).thenReturn(false);
        assertThat(service.triggerPreviewReport(request(ReportFormatEnum.CSV)).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        when(data.fetchReportData(any(), any(), any())).thenReturn(null);
        ResponseEntity<?> response = service.triggerPreviewReport(request(ReportFormatEnum.CSV));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((CommonResponseObject) response.getBody()).getMessage()).isNotBlank();
    }

    @Test
    void failuresAreReportedWithTheirDomainCodeAndMessage() throws Exception {
        when(data.fetchReportData(any(), any(), any())).thenThrow(new DataSourceException("db is down", "CODE_X"));
        ResponseEntity<?> dataFailure = service.triggerPreviewReport(request(ReportFormatEnum.CSV));
        assertThat(dataFailure.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(String.valueOf(dataFailure.getBody())).contains("CODE_X").contains("db is down");

        org.mockito.Mockito.doThrow(new DataSourceException("x", "DATA_SOURCE_DOWN")).when(data)
                .fetchReportData(any(), any(), any());
        assertThat(String.valueOf(service.triggerPreviewReport(request(ReportFormatEnum.CSV)).getBody()))
                .doesNotContain("\"x\"").contains("DATA_SOURCE_DOWN");

        org.mockito.Mockito.doReturn(iterator).when(data).fetchReportData(any(), any(), any());
        org.mockito.Mockito.doThrow(new ReportsExecutionException("render failed", "RENDER")).when(generator)
                .generatePreviewReportInMemory(any(), any(), any(), anyString(), any());
        assertThat(String.valueOf(service.triggerPreviewReport(request(ReportFormatEnum.CSV)).getBody()))
                .contains("RENDER").contains("render failed");

        org.mockito.Mockito.doThrow(new ReportsExecutionException(" ", "")).when(generator)
                .generatePreviewReportInMemory(any(), any(), any(), anyString(), any());
        assertThat(service.triggerPreviewReport(request(ReportFormatEnum.CSV)).getStatusCode())
                .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);

        org.mockito.Mockito.doThrow(new IllegalStateException("boom")).when(generator)
                .generatePreviewReportInMemory(any(), any(), any(), anyString(), any());
        String generic = String.valueOf(service.triggerPreviewReport(request(ReportFormatEnum.CSV)).getBody());
        assertThat(generic).doesNotContain("boom");
    }
}
