package com.matrimonial.api.controller.settings;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.service.identity.SelfRegistrationSettings;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.ratelimit.RateLimiterService;

@WebMvcTest(SelfRegistrationConfigController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class SelfRegistrationConfigControllerTest {
    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private SelfRegistrationSettings settings;
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;
    @MockBean
    private UamTokenVerifier tokenVerifier;
    @MockBean
    private UserRepository userRepository;
    @MockBean
    private UserSessionRepository userSessionRepository;

    private void stubDefaults() {
        when(settings.enabled()).thenReturn(true);
        when(settings.passwordAtSignup()).thenReturn(true);
        when(settings.showPlans()).thenReturn(true);
        when(settings.selfPurchaseEnabled()).thenReturn(false);
        when(settings.activationRequired()).thenReturn(true);
        when(settings.defaultOrganizationCode()).thenReturn("");
        when(settings.defaultCountryCode()).thenReturn("+91");
    }

    @Test
    void theSignInPageCanReadTheSwitchesWithoutAToken() throws Exception {
        stubDefaults();

        mockMvc.perform(get("/api/v1/matrimony/config/self-registration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.passwordAtSignup").value(true))
                .andExpect(jsonPath("$.selfPurchaseEnabled").value(false))
                .andExpect(jsonPath("$.showPlans").value(true))
                .andExpect(jsonPath("$.activationRequired").value(true))
                .andExpect(jsonPath("$.defaultCountryCode").value("+91"));
    }

    @Test
    void theOpsViewNeedsASignedInCaller() throws Exception {
        stubDefaults();

        mockMvc.perform(get("/api/v1/matrimony/ops/settings/self-registration")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void aSignedInStaffMemberSeesTheSameSettings() throws Exception {
        stubDefaults();
        when(settings.enabled()).thenReturn(false);

        mockMvc.perform(get("/api/v1/matrimony/ops/settings/self-registration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
    }
}
