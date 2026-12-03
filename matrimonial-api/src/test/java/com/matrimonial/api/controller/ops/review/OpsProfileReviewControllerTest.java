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
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.exception.InvalidReviewDecisionException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.ops.ProfileReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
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

@WebMvcTest(OpsProfileReviewController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsProfileReviewControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ProfileReviewService profileReviewService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void reviewQueueRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/profiles/review-queue"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void reviewQueueReturnsResultsForOpsRole() throws Exception {
        when(profileReviewService.reviewQueue(isNull(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                ProfileResponse.builder().id("profile-1").fullName("Alice")
                        .reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/profiles/review-queue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("profile-1"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void approveReturnsUpdatedProfile() throws Exception {
        ReviewDecisionRequest request = new ReviewDecisionRequest();
        request.setNotes("Looks good");

        when(profileReviewService.approve(eq("ops-1"), eq("profile-1"), any(ReviewDecisionRequest.class)))
                .thenReturn(ProfileResponse.builder().id("profile-1").reviewStatus(DomainEnums.ReviewStatus.APPROVED).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/profiles/profile-1/approve")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void rejectReturnsBadRequestWhenNotesMissing() throws Exception {
        ReviewDecisionRequest request = new ReviewDecisionRequest();

        when(profileReviewService.reject(eq("ops-1"), eq("profile-1"), any(ReviewDecisionRequest.class)))
                .thenThrow(new InvalidReviewDecisionException("A reason is required to reject a profile"));

        mockMvc.perform(post("/api/v1/matrimony/ops/profiles/profile-1/reject")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REVIEW_DECISION"));
    }
}
