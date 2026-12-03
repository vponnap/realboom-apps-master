package com.matrimonial.api.controller.settings;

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
import com.matrimonial.api.dto.PlatformConfigOptionResponse;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.config.PlatformConfigService;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PlatformConfigController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class PlatformConfigControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private PlatformConfigService platformConfigService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void listActiveOptionsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/config/options").param("category", "COMMUNITY"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "user-1")
    void listActiveOptionsReturnsOkForAuthenticatedUser() throws Exception {
        when(platformConfigService.listActiveOptions(eq(DomainEnums.ConfigCategory.COMMUNITY), org.mockito.ArgumentMatchers.isNull(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                PlatformConfigOptionResponse.builder().id("o1").category(DomainEnums.ConfigCategory.COMMUNITY)
                        .value("Telugu").active(true).displayOrder(0).build())));

        mockMvc.perform(get("/api/v1/matrimony/config/options").param("category", "COMMUNITY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].value").value("Telugu"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void listActiveOptionsPassesTheParentThroughForStatesAndCities() throws Exception {
        when(platformConfigService.listActiveOptions(eq(DomainEnums.ConfigCategory.STATE), eq("India"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(PlatformConfigOptionResponse.builder().id("s1").category(DomainEnums.ConfigCategory.STATE)
                        .value("Karnataka").parentValue("India").active(true).displayOrder(1).build())));

        mockMvc.perform(get("/api/v1/matrimony/config/options").param("category", "STATE").param("parentValue", "India"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].value").value("Karnataka"))
                .andExpect(jsonPath("$.content[0].parentValue").value("India"));
    }
}
