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
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.dto.SuccessStoryResponse;
import com.matrimonial.api.exception.InvalidReviewDecisionException;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.ops.SuccessStoryReviewService;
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

@WebMvcTest(OpsSuccessStoryController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsSuccessStoryControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SuccessStoryReviewService successStoryReviewService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void reviewQueueRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/success-stories/review-queue"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void reviewQueueReturnsResultsForOpsRole() throws Exception {
        when(successStoryReviewService.reviewQueue(isNull(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                SuccessStoryResponse.builder().id("story-1").status(DomainEnums.ReviewStatus.PENDING_REVIEW).build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/success-stories/review-queue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("story-1"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void approveReturnsUpdatedStory() throws Exception {
        when(successStoryReviewService.approve(eq("ops-1"), eq("story-1"), any(ReviewDecisionRequest.class)))
                .thenReturn(SuccessStoryResponse.builder().id("story-1").status(DomainEnums.ReviewStatus.APPROVED).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/success-stories/story-1/approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void rejectReturnsBadRequestWhenNotesMissing() throws Exception {
        ReviewDecisionRequest request = new ReviewDecisionRequest();

        when(successStoryReviewService.reject(eq("ops-1"), eq("story-1"), any(ReviewDecisionRequest.class)))
                .thenThrow(new InvalidReviewDecisionException("A reason is required to reject a success story"));

        mockMvc.perform(post("/api/v1/matrimony/ops/success-stories/story-1/reject")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REVIEW_DECISION"));
    }
}
