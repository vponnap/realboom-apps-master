package com.matrimonial.api.controller.ops.analytics;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.dto.AnalyticsSummaryResponse;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.dto.AnalyticsDemographicsResponse;
import com.matrimonial.api.dto.AnalyticsFunnelResponse;
import com.matrimonial.api.dto.AnalyticsRevenueResponse;
import com.matrimonial.api.dto.AnalyticsTimeSeriesResponse;
import com.matrimonial.api.service.ops.AnalyticsRangeService;
import com.matrimonial.api.service.ops.AnalyticsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OpsAnalyticsController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsAnalyticsControllerTest {
    @MockBean
    private AnalyticsRangeService analyticsRangeService;

    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AnalyticsService analyticsService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void summaryRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/analytics/summary"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void summaryReturnsOkForOpsRole() throws Exception {
        when(analyticsService.getSummary()).thenReturn(
                AnalyticsSummaryResponse.builder().totalUsers(100L).activeUsers(90L).build());

        mockMvc.perform(get("/api/v1/matrimony/ops/analytics/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(100))
                .andExpect(jsonPath("$.activeUsers").value(90));
    }

    @Test
    void everyRangeEndpointRequiresAuthentication() throws Exception {
        for (String path : List.of("timeseries", "funnel", "ops-performance", "revenue", "demographics")) {
            mockMvc.perform(get("/api/v1/matrimony/ops/analytics/" + path))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    @WithMockUser(username = "ops-1")
    void timeSeriesReturnsTheSharedAxisAndItsSeries() throws Exception {
        when(analyticsRangeService.timeSeries(any(), any(), any())).thenReturn(
                AnalyticsTimeSeriesResponse.builder()
                        .interval("DAY")
                        .from(Instant.parse("2026-01-05T00:00:00Z"))
                        .to(Instant.parse("2026-01-06T00:00:00Z"))
                        .buckets(List.of(Instant.parse("2026-01-05T00:00:00Z")))
                        .series(List.of(AnalyticsTimeSeriesResponse.Series.builder()
                                .key("signups").unit("COUNT").values(List.of(BigDecimal.valueOf(4))).build()))
                        .build());

        mockMvc.perform(get("/api/v1/matrimony/ops/analytics/timeseries").param("interval", "DAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interval").value("DAY"))
                .andExpect(jsonPath("$.series[0].key").value("signups"))
                .andExpect(jsonPath("$.series[0].values[0]").value(4));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void funnelStagesAreReturnedInOrderWithTheirConversions() throws Exception {
        when(analyticsRangeService.funnel(any(), any())).thenReturn(
                AnalyticsFunnelResponse.builder()
                        .from(Instant.parse("2026-01-05T00:00:00Z"))
                        .to(Instant.parse("2026-01-06T00:00:00Z"))
                        .stages(List.of(AnalyticsFunnelResponse.Stage.builder()
                                .key("signedUp").label("Signed up").count(10L)
                                .conversionFromStart(100d).build()))
                        .build());

        mockMvc.perform(get("/api/v1/matrimony/ops/analytics/funnel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stages[0].key").value("signedUp"))
                .andExpect(jsonPath("$.stages[0].count").value(10));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void revenueReportsGrossRefundedAndNetSeparately() throws Exception {
        when(analyticsRangeService.revenue(any(), any())).thenReturn(
                AnalyticsRevenueResponse.builder()
                        .grossCollected(Money.of(new BigDecimal("1000"), "INR"))
                        .totalRefunded(Money.of(new BigDecimal("250"), "INR"))
                        .netCollected(Money.of(new BigDecimal("750"), "INR"))
                        .byGateway(List.of())
                        .byProductType(List.of())
                        .build());

        mockMvc.perform(get("/api/v1/matrimony/ops/analytics/revenue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grossCollected.code").value("INR"))
                .andExpect(jsonPath("$.grossCollected.value").value(1000))
                .andExpect(jsonPath("$.totalRefunded.value").value(250))
                .andExpect(jsonPath("$.netCollected.value").value(750));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void demographicsTakeNoRangeBecauseTheyAreASnapshot() throws Exception {
        when(analyticsRangeService.demographics()).thenReturn(
                AnalyticsDemographicsResponse.builder()
                        .approvedProfiles(9L)
                        .topCities(List.of(AnalyticsDemographicsResponse.Bucket.builder()
                                .key("Hyderabad").total(9L).male(6L).female(3L).build()))
                        .build());

        mockMvc.perform(get("/api/v1/matrimony/ops/analytics/demographics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedProfiles").value(9))
                .andExpect(jsonPath("$.topCities[0].key").value("Hyderabad"));
    }
}
