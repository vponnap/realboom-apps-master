package com.railcab.reports.readiness.adapter.in.web;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.configuration.security.RateLimitService;
import com.railcab.reports.configuration.security.RateLimitingProperties;
import com.railcab.reports.readiness.application.ReportsReadinessService;
import com.railcab.reports.readiness.domain.ReadinessCheck;
import com.railcab.reports.readiness.domain.ReadinessReport;
import com.railcab.reports.readiness.domain.ReadinessStatus;
import com.railcab.reports.security.SecurityConfig;
import com.railcab.reports.setup.audit.service.AuditLogService;

/**
 * Web slice of {@code GET /api/v1/reports/internal/readiness} with the real security chain: the service token is
 * required (the gateway identity is not enough), blank or malformed parameters are 400 in the standard envelope, and
 * the response has the contract's shape.
 */
@WebMvcTest(InternalReadinessController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "railcab.reports.security.gateway-forward-key=test-gateway-forward-key",
        "railcab.reports.internal.service-token=test-service-token",
        "app.cors.allowed-origins=http://localhost:4200" })
class InternalReadinessControllerTest {

    private static final String PATH = "/api/v1/reports/internal/readiness";
    private static final String CODE = "PASUPU_KUMKUMA_MATRIMONY_APP";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ReportsReadinessService readiness;
    @MockBean
    private RateLimitService rateLimitService;
    @MockBean
    private RateLimitingProperties rateLimitingProperties;
    @MockBean
    private AuditLogService auditLogService;
    @MockBean
    private ArchivalSearchService archivalSearchService;

    private static ReadinessReport report() {
        return new ReadinessReport("reports", CODE, "org-a", Instant.parse("2026-10-26T10:15:30Z"), List.of(
                new ReadinessCheck("REPORTS_SYSTEM_CONFIGURATION_EXISTS", ReadinessStatus.PASS,
                        "readiness.reports.systemConfigurationExists.pass", Map.of(), null),
                new ReadinessCheck("REPORTS_TEMPLATE_EXISTS", ReadinessStatus.FAIL,
                        "readiness.reports.templateExists.fail", Map.of("templateCount", "0"),
                        "/reports/csearch/REPORTS_TEMPLATE?application=" + CODE)));
    }

    @Test
    void answersTheContractShapeWithTheServiceToken() throws Exception {
        when(readiness.evaluate(CODE, "org-a")).thenReturn(report());
        mockMvc.perform(get(PATH).param("applicationCode", " " + CODE + " ").param("tenantId", "org-a")
                .header("X-Rider-Service-Token", "test-service-token").header("X-Rider-Service-Name", "uam"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.responseObject.service").value("reports"))
                .andExpect(jsonPath("$.responseObject.applicationCode").value(CODE))
                .andExpect(jsonPath("$.responseObject.tenantId").value("org-a"))
                .andExpect(jsonPath("$.responseObject.evaluatedAt").value("2026-10-26T10:15:30Z"))
                .andExpect(jsonPath("$.responseObject.checks[0].id").value("REPORTS_SYSTEM_CONFIGURATION_EXISTS"))
                .andExpect(jsonPath("$.responseObject.checks[0].status").value("PASS"))
                .andExpect(jsonPath("$.responseObject.checks[0].params").isMap())
                .andExpect(jsonPath("$.responseObject.checks[0].fixPath").doesNotExist())
                .andExpect(jsonPath("$.responseObject.checks[1].messageKey").value("readiness.reports.templateExists.fail"))
                .andExpect(jsonPath("$.responseObject.checks[1].params.templateCount").value("0"))
                .andExpect(jsonPath("$.responseObject.checks[1].fixPath")
                        .value("/reports/csearch/REPORTS_TEMPLATE?application=" + CODE))
                .andExpect(jsonPath("$.responseObject.severity").doesNotExist());
    }

    @Test
    void refusesCallsWithoutTheServiceToken() throws Exception {
        mockMvc.perform(get(PATH).param("applicationCode", CODE).param("tenantId", "org-a"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(PATH).param("applicationCode", CODE).param("tenantId", "org-a")
                .header("X-Rider-Service-Token", "wrong")).andExpect(status().isUnauthorized());
        // a gateway-authenticated user is not a service
        mockMvc.perform(get(PATH).param("applicationCode", CODE).param("tenantId", "org-a")
                .header("X-Gateway-Token", "test-gateway-forward-key").header("X-User-Id", "admin-1")
                .header("X-Tenant-Id", "org-a")).andExpect(status().isUnauthorized());
        verify(readiness, never()).evaluate(anyString(), anyString());
    }

    @Test
    void blankOrMalformedParametersAre400InTheStandardEnvelope() throws Exception {
        mockMvc.perform(get(PATH).param("tenantId", "org-a").header("X-Rider-Service-Token", "test-service-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.statusCode").value(400))
                .andExpect(jsonPath("$.responseObject.code").value("INVALID_DATA"))
                .andExpect(jsonPath("$.message").value("applicationCode is required"));
        mockMvc.perform(get(PATH).param("applicationCode", CODE).param("tenantId", "  ")
                .header("X-Rider-Service-Token", "test-service-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("tenantId is required"));
        mockMvc.perform(get(PATH).param("applicationCode", CODE).param("tenantId", "bad org")
                .header("X-Rider-Service-Token", "test-service-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("tenantId is not a valid organization id"));
        mockMvc.perform(get(PATH).param("applicationCode", "A".repeat(65)).param("tenantId", "org-a")
                .header("X-Rider-Service-Token", "test-service-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("applicationCode is too long"));
        verify(readiness, never()).evaluate(anyString(), anyString());
    }
}
