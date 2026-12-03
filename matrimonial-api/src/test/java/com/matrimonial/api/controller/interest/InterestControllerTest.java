package com.matrimonial.api.controller.interest;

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
import com.matrimonial.api.dto.InterestResponse;
import com.matrimonial.api.dto.SendInterestRequest;
import com.matrimonial.api.exception.DuplicateInterestException;
import com.matrimonial.api.exception.InterestAccessDeniedException;
import com.matrimonial.api.exception.InvalidInterestStateException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.interest.InterestService;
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
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InterestController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class InterestControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private InterestService interestService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    @WithMockUser(username = "user-1")
    void sendInterestReturnsCreated() throws Exception {
        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        when(interestService.sendInterest(eq("user-1"), any(SendInterestRequest.class))).thenReturn(
                InterestResponse.builder().id("interest-1").status(DomainEnums.InterestStatus.PENDING).build());

        mockMvc.perform(post("/api/v1/matrimony/interests")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("interest-1"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void sendInterestReturnsConflictForDuplicate() throws Exception {
        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        when(interestService.sendInterest(eq("user-1"), any(SendInterestRequest.class)))
                .thenThrow(new DuplicateInterestException());

        mockMvc.perform(post("/api/v1/matrimony/interests")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_INTEREST"));
    }

    @Test
    void sendInterestRequiresAuthentication() throws Exception {
        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        mockMvc.perform(post("/api/v1/matrimony/interests")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"));
    }

    @Test
    @WithMockUser(username = "user-2")
    void acceptReturnsOk() throws Exception {
        when(interestService.acceptInterest("user-2", "interest-1")).thenReturn(
                InterestResponse.builder().id("interest-1").status(DomainEnums.InterestStatus.ACCEPTED).build());

        mockMvc.perform(post("/api/v1/matrimony/interests/interest-1/accept"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    @WithMockUser(username = "user-3")
    void acceptReturnsForbiddenWhenNotReceiver() throws Exception {
        when(interestService.acceptInterest("user-3", "interest-1"))
                .thenThrow(new InterestAccessDeniedException("Only the receiver can accept this interest", "INTEREST_ACCESS_DENIED.acceptNotReceiver"));

        mockMvc.perform(post("/api/v1/matrimony/interests/interest-1/accept"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("INTEREST_ACCESS_DENIED"));
    }

    @Test
    @WithMockUser(username = "user-2")
    void declineReturnsConflictWhenNotPending() throws Exception {
        when(interestService.declineInterest("user-2", "interest-1"))
                .thenThrow(new InvalidInterestStateException("Only a pending interest can be declined", "INVALID_INTEREST_STATE.notPendingDecline"));

        mockMvc.perform(post("/api/v1/matrimony/interests/interest-1/decline"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INVALID_INTEREST_STATE"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void withdrawReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/v1/matrimony/interests/interest-1"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "user-2")
    void listReceivedReturnsResults() throws Exception {
        when(interestService.listReceivedPage(eq("user-2"), eq(null), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                InterestResponse.builder().id("interest-1").status(DomainEnums.InterestStatus.PENDING).build())));

        mockMvc.perform(get("/api/v1/matrimony/interests/received"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("interest-1"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void getInterestWithReturnsNoContentWhenNoneExists() throws Exception {
        when(interestService.getInterestWith("user-1", "profile-2")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/matrimony/interests/with/profile-2"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "user-1")
    void getInterestWithReturnsOkWhenExists() throws Exception {
        when(interestService.getInterestWith("user-1", "profile-2")).thenReturn(
                Optional.of(InterestResponse.builder().id("interest-1").status(DomainEnums.InterestStatus.ACCEPTED).build()));

        mockMvc.perform(get("/api/v1/matrimony/interests/with/profile-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }
}
