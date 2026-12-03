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
import com.matrimonial.api.dto.CreateSubscriptionPlanRequest;
import com.matrimonial.api.dto.SubscriptionPlanResponse;
import com.matrimonial.api.exception.DuplicateSubscriptionPlanException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.payment.SubscriptionPlanService;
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

@WebMvcTest(OpsSubscriptionPlanController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsSubscriptionPlanControllerTest {
    @MockBean
    private com.matrimonial.api.service.payment.SubscriptionHistoryService subscriptionHistoryService;

    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SubscriptionPlanService subscriptionPlanService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    private CreateSubscriptionPlanRequest request() {
        CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest();
        request.setName("Premium Monthly");
        request.setDurationDays(30);
        request.setPrice(Money.of(new BigDecimal("299.00"), "INR"));
        return request;
    }

    @Test
    void createRequiresOpsRole() throws Exception {
        mockMvc.perform(post("/api/v1/matrimony/ops/subscription-plans")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void createReturnsCreatedOnSuccess() throws Exception {
        when(subscriptionPlanService.create(any(CreateSubscriptionPlanRequest.class))).thenReturn(
                SubscriptionPlanResponse.builder().id("plan-1").name("Premium Monthly").active(true).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/subscription-plans")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("plan-1"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void createReturnsConflictOnDuplicateName() throws Exception {
        when(subscriptionPlanService.create(any(CreateSubscriptionPlanRequest.class)))
                .thenThrow(new DuplicateSubscriptionPlanException());

        mockMvc.perform(post("/api/v1/matrimony/ops/subscription-plans")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_SUBSCRIPTION_PLAN"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void listAllReturnsResults() throws Exception {
        when(subscriptionPlanService.listAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                SubscriptionPlanResponse.builder().id("plan-1").name("Premium Monthly").build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/subscription-plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("plan-1"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void deactivateReturnsUpdatedPlan() throws Exception {
        when(subscriptionPlanService.deactivate("plan-1")).thenReturn(
                SubscriptionPlanResponse.builder().id("plan-1").active(false).build());

        mockMvc.perform(post("/api/v1/matrimony/ops/subscription-plans/plan-1/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }
}
