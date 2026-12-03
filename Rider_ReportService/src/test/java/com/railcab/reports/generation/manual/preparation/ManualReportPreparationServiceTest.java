package com.railcab.reports.generation.manual.preparation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.data.ReportDataService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.exception.ConfigMissingException;
import com.railcab.reports.generation.exception.NoDataFoundException;
import com.railcab.reports.generation.exception.ReportsExecutionException;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.util.report.UnifiedDataIterator;

class ManualReportPreparationServiceTest {

    private ReportConfigService configService;
    private ReportDataService dataService;
    private ReportMetadataService metadataService;
    private ReportDeliveryService deliveryService;
    private ManualReportPreparationService service;
    private ReportExecutionTracker tracker;
    private ReportSpec spec;
    private SystemConfiguration system;

    @BeforeEach
    void setUp() {
        configService = mock(ReportConfigService.class);
        dataService = mock(ReportDataService.class);
        metadataService = mock(ReportMetadataService.class);
        deliveryService = mock(ReportDeliveryService.class);
        Executor direct = Runnable::run;
        service = new ManualReportPreparationService(configService, dataService, metadataService, deliveryService, direct);
        tracker = new ReportExecutionTracker("t-1", "RIDES", "daily");
        spec = new ReportSpec();
        spec.setOutputFileName("daily");
        spec.setReportFormat(ReportFormatEnum.PDF);
        system = new SystemConfiguration();
    }

    private static CommonResponseObject response(boolean success, Object body) {
        return CommonResponseObject.buildResponse(success, "msg", body, success ? 200 : 409, Instant.now());
    }

    @Test
    void requestValidationNeedsAPayloadAndAProductName() {
        CommonRequestObject valid = new CommonRequestObject();
        valid.setProductName("RIDES");
        valid.setRequestObject(Map.of("a", "b"));
        service.validateRequest(valid, tracker);

        CommonRequestObject noPayload = new CommonRequestObject();
        noPayload.setProductName("RIDES");
        assertThatThrownBy(() -> service.validateRequest(noPayload, tracker)).isInstanceOf(BadRequestException.class);

        CommonRequestObject noProduct = new CommonRequestObject();
        noProduct.setRequestObject(Map.of("a", "b"));
        assertThatThrownBy(() -> service.validateRequest(noProduct, tracker)).isInstanceOf(BadRequestException.class);
        assertThat(tracker.getSteps()).hasSize(3);
    }

    @Test
    void theReportSpecIsLoadedFromTheConfiguration() {
        when(configService.loadSpecFromConfiguration("RIDES", "daily")).thenReturn(spec);
        assertThat(service.loadReportSpec("RIDES", "daily", tracker)).isSameAs(spec);

        when(configService.loadSpecFromConfiguration("RIDES", "other")).thenReturn(null);
        assertThatThrownBy(() -> service.loadReportSpec("RIDES", "other", tracker)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void rowCountRetrievalIsSkippedForCsvAndRetriedOnceWhenTheSourceIsDown() {
        spec.setReportFormat(ReportFormatEnum.CSV);
        assertThat(service.retrieveRowCountIfRequired(spec, system, null).getMessage()).contains("skipped");
        verify(dataService, never()).retrieveRowCount(any(), any(), any());

        spec.setReportFormat(ReportFormatEnum.XLSX);
        CommonResponseObject ok = response(true, Map.of("found", 3L));
        when(dataService.retrieveRowCount(system, spec, "m1")).thenReturn(ok);
        assertThat(service.retrieveRowCountIfRequired(spec, system, "m1")).isSameAs(ok);

        CommonResponseObject down = response(false, Map.of(ReportsConstants.KEY_FAILURE_CODE,
                ReportsConstants.USER_CODE_DATA_SOURCE_DOWN));
        when(dataService.retrieveRowCount(system, spec, "m2")).thenReturn(down, ok);
        assertThat(service.retrieveRowCountIfRequired(spec, system, "m2")).isSameAs(ok);
        verify(dataService, times(2)).retrieveRowCount(system, spec, "m2");
    }

    @Test
    void rowCountValidationOnlyAppliesToXlsxAndPdfAndFailsWhenTheLimitIsExceeded() {
        spec.setReportFormat(ReportFormatEnum.CSV);
        service.validateRowCountIfRequired(spec, system, null);
        verify(dataService, never()).rowDataValidation(any(), any(), any());

        spec.setReportFormat(ReportFormatEnum.PDF);
        when(dataService.rowDataValidation(system, spec, null)).thenReturn(response(true, null));
        service.validateRowCountIfRequired(spec, system, null);

        when(dataService.rowDataValidation(system, spec, "m1")).thenReturn(response(false, Map.of("allowed", 10)));
        assertThatThrownBy(() -> service.validateRowCountIfRequired(spec, system, "m1"))
                .isInstanceOf(ReportsExecutionException.class);

        when(dataService.rowDataValidation(system, spec, "m2")).thenReturn(response(false, "not a map"));
        assertThatThrownBy(() -> service.validateRowCountIfRequired(spec, system, "m2"))
                .isInstanceOf(ReportsExecutionException.class);
    }

    @Test
    void aSourceThatStaysDownSkipsValidationAfterOneRetry() {
        spec.setReportFormat(ReportFormatEnum.XLSX);
        CommonResponseObject down = response(false, Map.of(ReportsConstants.KEY_FAILURE_CODE,
                ReportsConstants.USER_CODE_DATA_SOURCE_DOWN));
        when(dataService.rowDataValidation(system, spec, null)).thenReturn(down);

        service.validateRowCountIfRequired(spec, system, null);

        verify(dataService, times(2)).rowDataValidation(system, spec, null);
    }

    @Test
    void systemConfigurationMustExistAndBeActive() throws Exception {
        ReportsMetadata metadata = new ReportsMetadata();
        when(configService.fetchSystemConfig("RIDES")).thenReturn(system);
        assertThat(service.loadSystemConfig("RIDES", spec, tracker, metadata, Instant.now())).isSameAs(system);

        when(configService.fetchSystemConfig("MISSING")).thenReturn(null);
        assertThatThrownBy(() -> service.loadSystemConfig("MISSING", spec, tracker, metadata, Instant.now()))
                .isInstanceOf(ConfigMissingException.class);
        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        assertThat(metadata.getFileStatus()).isEqualTo(FileStatusEnum.FAILED);
        verify(metadataService).persistExecution(any(), any(), any());
        verify(deliveryService).sendFailureNotification(anyString(), anyString(), anyString(), anyString(), any(), any());

        SystemConfiguration inactive = new SystemConfiguration();
        inactive.setActive(false);
        when(configService.fetchSystemConfig("OFF")).thenReturn(inactive);
        assertThatThrownBy(() -> service.loadSystemConfig("OFF", spec, tracker, new ReportsMetadata(), Instant.now()))
                .isInstanceOf(ConfigMissingException.class);
        verify(deliveryService).sendFailureNotification(anyString(), anyString(), anyString(), anyString(), any(),
                org.mockito.ArgumentMatchers.eq(inactive));
    }

    @Test
    void fetchingDataReturnsTheIteratorOrFailsWithTypedErrors() {
        UnifiedDataIterator data = mock(UnifiedDataIterator.class);
        when(data.hasData()).thenReturn(true);
        when(dataService.fetchReportData(system, spec, null)).thenReturn(data);
        assertThat(service.fetchReportData(spec, system, tracker, new ReportsMetadata(), null, Instant.now()))
                .isSameAs(data);

        UnifiedDataIterator empty = mock(UnifiedDataIterator.class);
        when(empty.hasData()).thenReturn(false);
        when(dataService.fetchReportData(system, spec, "empty")).thenReturn(empty);
        ReportsMetadata noData = new ReportsMetadata();
        assertThatThrownBy(() -> service.fetchReportData(spec, system, tracker, noData, "empty", Instant.now()))
                .isInstanceOf(NoDataFoundException.class);
        assertThat(noData.getFailureCode()).isEqualTo(ReportsConstants.USER_CODE_NO_DATA);

        when(dataService.fetchReportData(system, spec, "null")).thenReturn(null);
        assertThatThrownBy(() -> service.fetchReportData(spec, system, tracker, new ReportsMetadata(), "null", Instant.now()))
                .isInstanceOf(NoDataFoundException.class);

        when(dataService.fetchReportData(system, spec, "down")).thenThrow(new IllegalStateException("down"));
        ReportsMetadata downMetadata = new ReportsMetadata();
        assertThatThrownBy(() -> service.fetchReportData(spec, system, tracker, downMetadata, "down", Instant.now()))
                .isInstanceOf(DataSourceException.class);
        assertThat(downMetadata.getFailureCode()).isEqualTo(ReportsConstants.USER_CODE_DATA_SOURCE_DOWN);
        verify(metadataService, times(3)).persistExecution(any(), any(), any());
    }
}
