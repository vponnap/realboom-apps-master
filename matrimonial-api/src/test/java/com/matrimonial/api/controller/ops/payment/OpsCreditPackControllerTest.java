package com.matrimonial.api.controller.ops.payment;


import com.matrimonial.api.util.Money;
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
import com.matrimonial.api.dto.CreateCreditPackRequest;
import com.matrimonial.api.dto.CreditPackResponse;
import com.matrimonial.api.exception.DuplicateCreditPackException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.payment.CreditPackService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ops credit-pack management is retired: still OPS-only, every endpoint answers 410 CREDIT_PACKS_DISCONTINUED. */
@WebMvcTest(OpsCreditPackController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsCreditPackControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CreditPackService creditPackService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    private CreateCreditPackRequest request() {
        CreateCreditPackRequest request = new CreateCreditPackRequest();
        request.setName("5 Contact Reveals");
        request.setCreditType(DomainEnums.CreditType.CONTACT_REVEAL);
        request.setCreditAmount(5);
        request.setPrice(Money.of(new BigDecimal("99.00"), "INR"));
        return request;
    }

    @Test
    void createRequiresOpsRole() throws Exception {
        mockMvc.perform(post("/api/v1/matrimony/ops/credit-packs")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void createIsGone() throws Exception {
        expectGone(mockMvc.perform(post("/api/v1/matrimony/ops/credit-packs")
                .contentType("application/json")
                .content(objectMapper.writeValueAsString(request()))));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void listAllIsGone() throws Exception {
        expectGone(mockMvc.perform(get("/api/v1/matrimony/ops/credit-packs")));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void deactivateIsGone() throws Exception {
        expectGone(mockMvc.perform(post("/api/v1/matrimony/ops/credit-packs/pack-1/deactivate")));
    }

    private static void expectGone(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        result.andExpect(status().isGone())
                .andExpect(jsonPath("$.errorCode").value("CREDIT_PACKS_DISCONTINUED"));
    }
}
