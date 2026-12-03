package com.matrimonial.api.controller.story;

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
import com.matrimonial.api.dto.SubmitSuccessStoryRequest;
import com.matrimonial.api.dto.SuccessStoryResponse;
import com.matrimonial.api.exception.InvalidSuccessStoryException;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.story.SuccessStoryService;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SuccessStoryController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class SuccessStoryControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SuccessStoryService successStoryService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void submitRequiresAuthentication() throws Exception {
        SubmitSuccessStoryRequest request = new SubmitSuccessStoryRequest();
        request.setPartnerProfileId("profile-2");
        request.setTitle("Our story");
        request.setStory("We met here");

        mockMvc.perform(post("/api/v1/matrimony/success-stories")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "user-1")
    void submitReturnsCreatedOnSuccess() throws Exception {
        SubmitSuccessStoryRequest request = new SubmitSuccessStoryRequest();
        request.setPartnerProfileId("profile-2");
        request.setTitle("Our story");
        request.setStory("We met here");

        when(successStoryService.submitStory(eq("user-1"), any(SubmitSuccessStoryRequest.class)))
                .thenReturn(SuccessStoryResponse.builder().id("story-1").status(DomainEnums.ReviewStatus.PENDING_REVIEW).build());

        mockMvc.perform(post("/api/v1/matrimony/success-stories")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("story-1"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void submitReturnsBadRequestForSelfSubmission() throws Exception {
        SubmitSuccessStoryRequest request = new SubmitSuccessStoryRequest();
        request.setPartnerProfileId("profile-1");
        request.setTitle("Our story");
        request.setStory("We met here");

        when(successStoryService.submitStory(eq("user-1"), any(SubmitSuccessStoryRequest.class)))
                .thenThrow(new InvalidSuccessStoryException("You cannot submit a success story about yourself", "INVALID_SUCCESS_STORY.selfSubmission"));

        mockMvc.perform(post("/api/v1/matrimony/success-stories")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_SUCCESS_STORY"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void listApprovedReturnsResults() throws Exception {
        when(successStoryService.listApprovedStories(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                SuccessStoryResponse.builder().id("story-1").status(DomainEnums.ReviewStatus.APPROVED).build())));

        mockMvc.perform(get("/api/v1/matrimony/success-stories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("story-1"));
    }

    @Test
    void listMineRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/success-stories/mine"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "user-1")
    void listMineReturnsOwnSubmissionsRegardlessOfStatus() throws Exception {
        when(successStoryService.listMySubmittedStories(eq("user-1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                SuccessStoryResponse.builder().id("story-1").status(DomainEnums.ReviewStatus.PENDING_REVIEW).build())));

        mockMvc.perform(get("/api/v1/matrimony/success-stories/mine"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("story-1"))
                .andExpect(jsonPath("$.content[0].status").value("PENDING_REVIEW"));
    }
}
