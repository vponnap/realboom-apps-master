package com.matrimonial.api.controller.settings;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.dto.SecurityPolicyRequest;
import com.matrimonial.api.dto.SecurityPolicyResponse;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SecurityPolicyController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class SecurityPolicyControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SecurityPolicyService securityPolicyService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void getPolicyRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/security-policy"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void getPolicyReturnsCurrentPolicy() throws Exception {
        when(securityPolicyService.getPolicy()).thenReturn(SecurityPolicyResponse.builder()
                .sessionTimeoutMinutes(30).passwordRotationDays(90).updatedAt(Instant.now()).build());

        mockMvc.perform(get("/api/v1/matrimony/ops/security-policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionTimeoutMinutes").value(30))
                .andExpect(jsonPath("$.passwordRotationDays").value(90));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updatePolicyReturnsBadRequestWhenOutOfRange() throws Exception {
        SecurityPolicyRequest request = new SecurityPolicyRequest();
        request.setSessionTimeoutMinutes(1);
        request.setPasswordRotationDays(90);

        mockMvc.perform(put("/api/v1/matrimony/ops/security-policy")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updatePolicyReturnsOkOnSuccess() throws Exception {
        SecurityPolicyRequest request = new SecurityPolicyRequest();
        request.setSessionTimeoutMinutes(45);
        request.setPasswordRotationDays(60);

        when(securityPolicyService.updatePolicy(any(SecurityPolicyRequest.class), eq("ops-1"))).thenReturn(
                SecurityPolicyResponse.builder().sessionTimeoutMinutes(45).passwordRotationDays(60)
                        .updatedAt(Instant.now()).updatedByUserId("ops-1").build());

        mockMvc.perform(put("/api/v1/matrimony/ops/security-policy")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionTimeoutMinutes").value(45));

        verify(securityPolicyService).updatePolicy(any(SecurityPolicyRequest.class), eq("ops-1"));
    }
}
