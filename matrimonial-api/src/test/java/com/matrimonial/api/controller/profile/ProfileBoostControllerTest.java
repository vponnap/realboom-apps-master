package com.matrimonial.api.controller.profile;

import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.dto.ProfileBoostResponse;
import com.matrimonial.api.exception.InsufficientCreditsException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.payment.ProfileBoostService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProfileBoostController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class ProfileBoostControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ProfileBoostService profileBoostService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void activateRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/matrimony/profile-boosts/activate"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "user-1")
    void activateReturnsBoostedUntil() throws Exception {
        Instant boostedUntil = Instant.parse("2026-01-01T00:00:00Z");
        when(profileBoostService.activate("user-1")).thenReturn(
                ProfileBoostResponse.builder().boostedUntil(boostedUntil).build());

        mockMvc.perform(post("/api/v1/matrimony/profile-boosts/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boostedUntil").value("2026-01-01T00:00:00Z"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void activateReturnsConflictWhenNoCreditsAvailable() throws Exception {
        when(profileBoostService.activate("user-1")).thenThrow(new InsufficientCreditsException());

        mockMvc.perform(post("/api/v1/matrimony/profile-boosts/activate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_CREDITS"));
    }
}
