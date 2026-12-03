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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PublicPlatformConfigController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class PublicPlatformConfigControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;
    @MockBean
    private PlatformConfigService platformConfigService;
    @MockBean
    private UamTokenVerifier tokenVerifier;
    @MockBean
    private UserRepository userRepository;
    @MockBean
    private UserSessionRepository userSessionRepository;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listsTheActiveOptionsWithoutAnyToken() throws Exception {
        when(platformConfigService.listActiveOptions(eq(DomainEnums.ConfigCategory.STATE), eq("India"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(PlatformConfigOptionResponse.builder().id("s1").category(DomainEnums.ConfigCategory.STATE)
                        .value("Goa").parentValue("India").active(true).displayOrder(1).build())));

        mockMvc.perform(get("/api/v1/matrimony/config/public-options").param("category", "STATE").param("parentValue", "India"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].value").value("Goa"));
    }

    @Test
    void capsThePageSizeASignedOutCallerMayAskFor() throws Exception {
        when(platformConfigService.listActiveOptions(any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/matrimony/config/public-options").param("category", "CITY").param("size", "100000"))
                .andExpect(status().isOk());

        org.mockito.Mockito.verify(platformConfigService).listActiveOptions(eq(DomainEnums.ConfigCategory.CITY), org.mockito.ArgumentMatchers.isNull(),
                argThat((Pageable p) -> p.getPageSize() == PublicPlatformConfigController.MAX_PAGE_SIZE));
    }

    @Test
    void anUnknownListIsABadRequestNotAServerError() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/config/public-options").param("category", "SECRETS"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyReadingIsPublic() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/matrimony/config/public-options").param("category", "CITY"))
                .andExpect(status().isUnauthorized());
    }
}
