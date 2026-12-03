package com.railcab.reports.setup.stats.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.setup.stats.dto.ActiveProductResponse;
import com.railcab.reports.setup.stats.dto.SwitchPieChartResVO;
import com.railcab.reports.setup.stats.service.StatsService;
import com.railcab.reports.util.HelperUtil;

class StatsControllerTest {

    private StatsService service;
    private HelperUtil helper;
    private StatsController controller;

    @BeforeEach
    void setUp() {
        service = mock(StatsService.class);
        helper = mock(HelperUtil.class);
        controller = new StatsController(service, helper);
    }

    private static CommonRequestObject request() {
        return CommonRequestObject.buildRequest(true, null, Map.of("graphName", "REPORTS_BY_SLOTS"));
    }

    @Test
    void countsAreReturnedWhenPresentAndReportedMissingOtherwise() throws Exception {
        when(service.getReportsCountByType(any())).thenReturn(Map.of("total", 3));

        ResponseEntity<CommonResponseObject> ok = controller.getTodayReportsCount(request());

        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        when(service.getReportsCountByType(any())).thenReturn(Map.of());
        assertThatThrownBy(() -> controller.getTodayReportsCount(request())).isInstanceOf(DataNotFoundException.class);
        when(service.getReportsCountByType(any())).thenReturn(null);
        assertThatThrownBy(() -> controller.getTodayReportsCount(request())).isInstanceOf(DataNotFoundException.class);
    }

    @Test
    void invalidBodiesAreRejectedByTheSharedValidator() {
        doThrow(new IllegalArgumentException("body")).when(helper).validateRequest(any(), any());

        assertThatThrownBy(() -> controller.getTodayReportsCount(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.getDeliveryChannelPerformance(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.getReportsAnalytics(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void activeProductsDistinguishMissingBodyEmptyResultAndDatabaseFailure() {
        when(service.getTodayActiveProducts(any())).thenReturn(List.of(new ActiveProductResponse()));
        assertThat(controller.getTodayActiveProducts(request()).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThatThrownBy(() -> controller.getTodayActiveProducts(CommonRequestObject.buildRequest(true, null, null)))
                .isInstanceOf(IllegalArgumentException.class);

        when(service.getTodayActiveProducts(any())).thenReturn(List.of());
        assertThatThrownBy(() -> controller.getTodayActiveProducts(request())).isInstanceOf(DataNotFoundException.class);
        when(service.getTodayActiveProducts(any())).thenReturn(null);
        assertThatThrownBy(() -> controller.getTodayActiveProducts(request())).isInstanceOf(DataNotFoundException.class);

        when(service.getTodayActiveProducts(any())).thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> controller.getTodayActiveProducts(request()))
                .isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void deliveryPerformanceIsShapedAsSuccessAndFailureSeries() {
        when(service.getDeliveryChannelPerformance(any())).thenReturn(List.of(
                Map.of("deliveryChannel", "EMAIL", "successCount", 5L, "failedCount", 1L),
                Map.of("deliveryChannel", "SFTP", "successCount", 2L, "failedCount", 0L)));

        ResponseEntity<CommonResponseObject> response = controller.getDeliveryChannelPerformance(request());

        SwitchPieChartResVO chart = (SwitchPieChartResVO) response.getBody().getResponseObject();
        assertThat(chart.getLabels()).containsExactly("EMAIL", "SFTP");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> series = (List<Map<String, Object>>) chart.getData();
        assertThat(series).hasSize(2);
        assertThat(series.get(0).values()).contains(List.of(5L, 2L));
        assertThat(series.get(1).values()).contains(List.of(1L, 0L));
    }

    @Test
    void emptyDeliveryPerformanceIsReportedMissing() {
        when(service.getDeliveryChannelPerformance(any())).thenReturn(List.of());
        assertThatThrownBy(() -> controller.getDeliveryChannelPerformance(request()))
                .isInstanceOf(DataNotFoundException.class);
        when(service.getDeliveryChannelPerformance(any())).thenReturn(null);
        assertThatThrownBy(() -> controller.getDeliveryChannelPerformance(request()))
                .isInstanceOf(DataNotFoundException.class);
    }

    @Test
    void analyticsAreReturnedOrReportedMissing() throws Exception {
        when(service.getUnifiedReportAnalytics(any())).thenReturn(Map.of("k", "v"));
        assertThat(controller.getReportsAnalytics(request()).getStatusCode()).isEqualTo(HttpStatus.OK);

        when(service.getUnifiedReportAnalytics(any())).thenReturn(Map.of());
        assertThatThrownBy(() -> controller.getReportsAnalytics(request())).isInstanceOf(DataNotFoundException.class);
        when(service.getUnifiedReportAnalytics(any())).thenReturn(null);
        assertThatThrownBy(() -> controller.getReportsAnalytics(request())).isInstanceOf(DataNotFoundException.class);
    }
}
