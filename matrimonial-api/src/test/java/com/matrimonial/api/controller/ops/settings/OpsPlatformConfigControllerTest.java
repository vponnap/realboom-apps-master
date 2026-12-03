package com.matrimonial.api.controller.ops.settings;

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
import com.matrimonial.api.dto.CreatePlatformConfigOptionRequest;
import com.matrimonial.api.dto.PlatformConfigOptionResponse;
import com.matrimonial.api.exception.DuplicatePlatformConfigOptionException;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OpsPlatformConfigController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsPlatformConfigControllerTest {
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
    void listAllOptionsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/config/options").param("category", "COMMUNITY"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void listAllOptionsReturnsResultsForOpsRole() throws Exception {
        when(platformConfigService.listAllOptions(eq(DomainEnums.ConfigCategory.COMMUNITY), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                PlatformConfigOptionResponse.builder().id("o1").category(DomainEnums.ConfigCategory.COMMUNITY)
                        .value("Telugu").active(false).displayOrder(0).build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/config/options").param("category", "COMMUNITY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].active").value(false));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void createOptionReturnsCreated() throws Exception {
        CreatePlatformConfigOptionRequest request = new CreatePlatformConfigOptionRequest();
        request.setCategory(DomainEnums.ConfigCategory.COMMUNITY);
        request.setValue("Telugu");

        when(platformConfigService.createOption(any(CreatePlatformConfigOptionRequest.class)))
                .thenReturn(PlatformConfigOptionResponse.builder().id("o1").category(DomainEnums.ConfigCategory.COMMUNITY)
                        .value("Telugu").active(true).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/config/options")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.value").value("Telugu"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void createOptionReturnsConflictForDuplicate() throws Exception {
        CreatePlatformConfigOptionRequest request = new CreatePlatformConfigOptionRequest();
        request.setCategory(DomainEnums.ConfigCategory.COMMUNITY);
        request.setValue("Telugu");

        when(platformConfigService.createOption(any(CreatePlatformConfigOptionRequest.class)))
                .thenThrow(new DuplicatePlatformConfigOptionException());

        mockMvc.perform(post("/api/v1/matrimony/ops/config/options")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_PLATFORM_CONFIG_OPTION"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void activateReturnsUpdatedOption() throws Exception {
        when(platformConfigService.activate("o1")).thenReturn(
                PlatformConfigOptionResponse.builder().id("o1").active(true).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/config/options/o1/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void deactivateReturnsUpdatedOption() throws Exception {
        when(platformConfigService.deactivate("o1")).thenReturn(
                PlatformConfigOptionResponse.builder().id("o1").active(false).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/config/options/o1/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }
}
