package com.matrimonial.api.controller.internal;

import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.config.InternalServiceConstants;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.config.InternalServiceSecurityConfig;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.exception.ProfileAlreadyExistsException;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.service.profile.ProfileProvisioningService;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InternalProfileController.class)
@Import({InternalServiceSecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class,
        I18nConfig.class, RateLimiterService.class})
@EnableConfigurationProperties(InternalServiceProperties.class)
@TestPropertySource(properties = "app.internal.service-token=test-service-token")
class InternalProfileControllerTest {
    private static final String TOKEN = "test-service-token";
    private static final String BODY = """
            {"userId":"u-1","referralCode":"ABC12345",
             "profile":{"fullName":"Asha Rao","gender":"FEMALE","dateOfBirth":"1999-04-12","maritalStatus":"NEVER_MARRIED"}}""";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ProfileProvisioningService provisioningService;
    @MockBean
    private UamTokenVerifier tokenVerifier;
    @MockBean
    private UserRepository userRepository;
    @MockBean
    private UserSessionRepository userSessionRepository;
    @MockBean
    private SecurityPolicyService securityPolicyService;
    @MockBean
    private OperationalSettingsService operationalSettingsService;

    @Test
    void createsTheProfileForACallerHoldingTheServiceToken() throws Exception {
        when(provisioningService.provision(eq("u-1"), any(), eq("ABC12345"), any(), any()))
                .thenReturn(ProfileResponse.builder().id("p-1").fullName("Asha Rao").build());

        mockMvc.perform(post("/api/v1/internal/profiles")
                        .header(InternalServiceConstants.SERVICE_TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("p-1"));
    }

    @Test
    void refusesACallWithoutTheToken() throws Exception {
        mockMvc.perform(post("/api/v1/internal/profiles").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"));

        verifyNoInteractions(provisioningService);
    }

    @Test
    void refusesAWrongToken() throws Exception {
        mockMvc.perform(post("/api/v1/internal/profiles")
                        .header(InternalServiceConstants.SERVICE_TOKEN_HEADER, "wrong")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(provisioningService);
    }

    @Test
    @WithMockUser(username = "customer-1", roles = "CUSTOMER")
    void anEndUserCannotReachItEvenWhenSignedIn() throws Exception {
        mockMvc.perform(post("/api/v1/internal/profiles").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().is4xxClientError());

        verifyNoInteractions(provisioningService);
    }

    @Test
    void anExistingProfileAnswers409SoTheCallerCanRetrySafely() throws Exception {
        when(provisioningService.provision(any(), any(), any(), any(), any())).thenThrow(new ProfileAlreadyExistsException());

        mockMvc.perform(post("/api/v1/internal/profiles")
                        .header(InternalServiceConstants.SERVICE_TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("PROFILE_ALREADY_EXISTS"));
    }

    @Test
    void rejectsAProfileMissingRequiredFields() throws Exception {
        mockMvc.perform(post("/api/v1/internal/profiles")
                        .header(InternalServiceConstants.SERVICE_TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"u-1\",\"profile\":{\"fullName\":\"\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        verify(provisioningService, org.mockito.Mockito.never()).provision(any(), any(), any(), any(), any());
    }
}
