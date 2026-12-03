package com.matrimonial.api.controller.ops.review;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.ReportDecisionRequest;
import com.matrimonial.api.dto.ReportResponse;
import com.matrimonial.api.exception.InvalidReportDecisionException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.ops.ReportReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OpsReportController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsReportControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ReportReviewService reportReviewService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void reviewQueueRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/reports"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void reviewQueueReturnsResultsForOpsRole() throws Exception {
        when(reportReviewService.reviewQueue(isNull(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                ReportResponse.builder().id("report-1").reason(DomainEnums.ReportReason.SPAM)
                        .status(DomainEnums.ReportStatus.PENDING).build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("report-1"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void dismissReturnsUpdatedReport() throws Exception {
        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("Not a real issue");

        when(reportReviewService.dismiss(eq("ops-1"), eq("report-1"), any(ReportDecisionRequest.class)))
                .thenReturn(ReportResponse.builder().id("report-1").status(DomainEnums.ReportStatus.DISMISSED).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/reports/report-1/dismiss")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISMISSED"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void actionReturnsBadRequestWhenNotesMissing() throws Exception {
        ReportDecisionRequest request = new ReportDecisionRequest();

        when(reportReviewService.action(eq("ops-1"), eq("report-1"), any(ReportDecisionRequest.class)))
                .thenThrow(new InvalidReportDecisionException("A reason is required to action a report"));

        mockMvc.perform(post("/api/v1/matrimony/ops/reports/report-1/action")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REPORT_DECISION"));
    }
}
