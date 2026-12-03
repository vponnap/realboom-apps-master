package com.railcab.reports.setup.reportsconfig.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.observability.ReportsMetrics;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.service.ReportsConfigurationService;
import com.railcab.reports.util.HelperUtil;

class ReportsConfigurationControllerTest {

    private ReportsConfigurationService service;
    private ArchivalSearchService archival;
    private ReportsMetrics metrics;
    private ReportAccessScopeService scope;
    private HelperUtil helper;
    private ReportsConfigurationController controller;

    @BeforeEach
    void setUp() {
        service = mock(ReportsConfigurationService.class);
        archival = mock(ArchivalSearchService.class);
        metrics = mock(ReportsMetrics.class);
        scope = mock(ReportAccessScopeService.class);
        helper = mock(HelperUtil.class);
        controller = new ReportsConfigurationController(service, archival, metrics, scope, helper);
    }

    private static CommonRequestObject request(Object body) {
        return CommonRequestObject.buildRequest(true, null, body);
    }

    @Test
    void creatingRecordsMetricsForSuccessAndFailure() {
        ReportsConfiguration saved = new ReportsConfiguration();
        when(service.createOrUpdateReportConfiguration(any(), anyBoolean())).thenReturn(saved);
        CommonRequestObject draft = request(Map.of("productName", "RIDES"));
        draft.setAutoSave(true);

        ResponseEntity<?> response = controller.createReport(draft);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        verify(metrics).recordReportConfigCreate(eq(true), eq(true), anyLong());

        when(service.createOrUpdateReportConfiguration(any(), anyBoolean())).thenThrow(new IllegalStateException("db"));
        assertThatThrownBy(() -> controller.createReport(request(Map.of("productName", "RIDES"))))
                .isInstanceOf(IllegalStateException.class);
        verify(metrics).recordReportConfigCreate(eq(false), eq(false), anyLong());
    }

    @Test
    void invalidRequestsAreRejectedByTheValidatorBeforeAnyWork() {
        doThrow(new IllegalArgumentException("body")).when(helper).validateRequest(any(), any());

        assertThatThrownBy(() -> controller.createReport(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.updateReport(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.getById(null)).isInstanceOf(IllegalArgumentException.class);
        verify(service, never()).createOrUpdateReportConfiguration(any(), anyBoolean());
    }

    @Test
    void updateAndInquiryRequireAnId() {
        ReportsConfiguration config = new ReportsConfiguration();
        when(service.updateReportConfiguration(eq("c1"), any())).thenReturn(config);
        when(service.getReportConfigurationById("c1")).thenReturn(config);

        assertThat(controller.updateReport(request(Map.of("id", "c1"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.getById(request(Map.of("id", "c1"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> controller.updateReport(request(Map.of("productName", "x"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.getById(request(Map.of("id", " "))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Map<String, Object> config(Object specs) {
        Map<String, Object> config = new HashMap<>();
        config.put("name", "c");
        if (specs != null) {
            config.put("reportSpecifications", specs);
        }
        return config;
    }

    @Test
    void searchHidesSpecificationsTheCallerMayNotSeeAndDropsEmptiedConfigurations() {
        Map<String, Object> allowed = Map.of("code", "ok");
        Map<String, Object> denied = Map.of("code", "no");
        when(scope.canAccessSnapshot(allowed)).thenReturn(true);
        when(scope.canAccessSnapshot(denied)).thenReturn(false);
        Map<String, Object> mixed = config(new ArrayList<>(List.of(allowed, denied, "not-a-map")));
        Map<String, Object> onlyDenied = config(new ArrayList<>(List.of(denied)));
        Map<String, Object> noSpecs = config(null);
        ArchivalSearchResponse found = new ArchivalSearchResponse();
        found.setResults(new ArrayList<>(List.of(mixed, onlyDenied, noSpecs)));
        found.setTotal(3);
        when(archival.search(any())).thenReturn(found);

        ResponseEntity<?> response = controller.search(request(Map.of("searchField", "x")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(found.getResults()).containsExactly(mixed, noSpecs);
        assertThat((List<?>) mixed.get("reportSpecifications")).isEqualTo(List.of(allowed));
        assertThat(found.getTotal()).isEqualTo(2);
        ArgumentCaptor<ArchivalSearchRequest> payload = ArgumentCaptor.forClass(ArchivalSearchRequest.class);
        verify(archival).search(payload.capture());
        assertThat(payload.getValue().getCollectionName()).isNotBlank();
    }

    @Test
    void searchToleratesEmptyAnswers() {
        when(archival.search(any())).thenReturn(null);
        assertThat(controller.search(request(Map.of("searchField", "x"))).getStatusCode()).isEqualTo(HttpStatus.OK);

        when(archival.search(any())).thenReturn(new ArchivalSearchResponse());
        assertThat(controller.search(request(Map.of("searchField", "x"))).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void listingClampsPagingParameters() {
        when(service.getAllReportConfigurations(any())).thenReturn(new PageImpl<>(List.of()));
        CommonRequestObject paged = request(null);
        paged.setPage(3);
        paged.setSize(100000);

        controller.getAll(paged);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).getAllReportConfigurations(pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(3);
        assertThat(pageable.getValue().getPageSize()).isLessThanOrEqualTo(1000);

        CommonRequestObject bad = request(null);
        bad.setPage(-1);
        bad.setSize(0);
        controller.getAll(bad);
        controller.getAll(request(null));
        assertThatThrownBy(() -> controller.getAll(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deletingAndFormatLookupValidateTheirInput() {
        assertThat(controller.delete(request(Map.of("id", "c1"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(service).deleteConfigById("c1");
        assertThatThrownBy(() -> controller.delete(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.delete(request(null))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.delete(request(Map.of("id", " "))))
                .isInstanceOf(IllegalArgumentException.class);

        when(service.getReportFormats("RIDES")).thenReturn(List.of());
        assertThat(controller.getReportFormats(request(Map.of("productName", "RIDES"))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> controller.getReportFormats(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.getReportFormats(request(Map.of("productName", " "))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rollbackNeedsACodeAndAPositiveVersion() {
        when(service.rollbackReport("R1", 2)).thenReturn(new ReportSpec());

        assertThat(controller.rollbackReport("R1", 2).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> controller.rollbackReport(" ", 2)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.rollbackReport(null, 2)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.rollbackReport("R1", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.rollbackReport("R1", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deletingASpecificationRequiresProductAndCode() {
        when(service.deleteReportSpec("RIDES", "R1")).thenReturn(new ReportSpec());

        assertThat(controller.deleteReportSpec(request(Map.of("productName", "RIDES", "reportCode", "R1")))
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.deleteReportSpec(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.deleteReportSpec(request(null)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.deleteReportSpec(request(Map.of("reportCode", "R1"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.deleteReportSpec(request(Map.of("productName", "RIDES", "reportCode", " ")))
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
