package com.matrimonial.api.controller.ops.relationship;

import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.dto.MatchDigestSummaryResponse;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.matchmaking.MatchDigestService;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OpsMatchDigestController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class,
        RateLimiterService.class, CorsProperties.class})
class OpsMatchDigestControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MatchDigestService matchDigestService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void sendDigestsRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/matrimony/ops/matchmaking/digests/send"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void sendDigestsReturnsSummaryForOpsRole() throws Exception {
        when(matchDigestService.sendDigests()).thenReturn(
                MatchDigestSummaryResponse.builder().profilesConsidered(10).digestsSent(4).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/matchmaking/digests/send"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profilesConsidered").value(10))
                .andExpect(jsonPath("$.digestsSent").value(4));
    }
}
