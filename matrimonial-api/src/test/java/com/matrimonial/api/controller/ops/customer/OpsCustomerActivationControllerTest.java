package com.matrimonial.api.controller.ops.customer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.PendingCustomerResponse;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.ops.CustomerActivationService;
import com.matrimonial.api.service.ratelimit.RateLimiterService;

@WebMvcTest(OpsCustomerActivationController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsCustomerActivationControllerTest {
    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private CustomerActivationService activationService;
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

    @Test
    @WithMockUser(username = "ops-1")
    void theQueueCanBeFilteredBySourceAndShowsWhereEachCustomerCameFrom() throws Exception {
        when(activationService.listPending(any(Pageable.class), eq(DomainEnums.RegistrationSource.SELF))).thenReturn(new PageImpl<>(List.of(
                PendingCustomerResponse.builder().userId("u1").registrationSource(DomainEnums.RegistrationSource.SELF).build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/customers/pending-activation").param("source", "SELF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].registrationSource").value("SELF"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void noSourceMeansEveryone() throws Exception {
        when(activationService.listPending(any(Pageable.class), eq(null))).thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/matrimony/ops/customers/pending-activation")).andExpect(status().isOk());

        verify(activationService).listPending(any(Pageable.class), eq(null));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void anUnknownSourceIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/customers/pending-activation").param("source", "FRIEND"))
                .andExpect(status().isBadRequest());
    }
}
