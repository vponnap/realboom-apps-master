package com.matrimonial.api.controller.payment;

import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.SubscriptionPlanResponse;
import com.matrimonial.api.dto.PurchaseCheckoutResponse;
import com.matrimonial.api.dto.SubscriptionResponse;
import com.matrimonial.api.exception.PaymentNotSucceededException;
import com.matrimonial.api.exception.SubscriptionNotFoundException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.payment.SubscriptionPlanService;
import com.matrimonial.api.service.payment.SubscriptionService;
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
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SubscriptionController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class SubscriptionControllerTest {
    @MockBean
    private com.matrimonial.api.service.payment.SubscriptionHistoryService subscriptionHistoryService;

    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SubscriptionPlanService subscriptionPlanService;

    @MockBean
    private SubscriptionService subscriptionService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;

    @MockBean
    private com.matrimonial.api.service.identity.SelfRegistrationSettings selfRegistration;

    @org.junit.jupiter.api.BeforeEach
    void selfPurchaseOn() {
        when(selfRegistration.selfPurchaseEnabled()).thenReturn(true);
    }

    @Test
    @WithMockUser(username = "user-1")
    void purchaseAndConfirmAreRefusedWhileSelfPurchaseIsOffAndNothingIsStarted() throws Exception {
        when(selfRegistration.selfPurchaseEnabled()).thenReturn(false);

        mockMvc.perform(post("/api/v1/matrimony/subscriptions/purchase/plan-1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("SELF_PURCHASE_DISABLED"));
        mockMvc.perform(post("/api/v1/matrimony/subscriptions/confirm/txn-1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("SELF_PURCHASE_DISABLED"));

        org.mockito.Mockito.verifyNoInteractions(subscriptionService);
    }

    @Test
    @WithMockUser(username = "user-1")
    void thePlansListStaysReadableWhileSelfPurchaseIsOff() throws Exception {
        when(selfRegistration.selfPurchaseEnabled()).thenReturn(false);
        when(subscriptionPlanService.listActive(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                SubscriptionPlanResponse.builder().id("plan-1").name("Gold").active(true).build())));

        mockMvc.perform(get("/api/v1/matrimony/subscription-plans")).andExpect(status().isOk());
    }



    @Test
    void listAvailablePlansRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/subscription-plans"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "user-1")
    void listAvailablePlansReturnsActivePlans() throws Exception {
        when(subscriptionPlanService.listActive(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                SubscriptionPlanResponse.builder().id("plan-1").name("Premium Monthly").active(true).build())));

        mockMvc.perform(get("/api/v1/matrimony/subscription-plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("plan-1"));
    }

    @Test
    void purchaseRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/matrimony/subscriptions/purchase/plan-1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "user-1")
    void purchaseReturnsCreatedWithCheckoutInfo() throws Exception {
        when(subscriptionService.purchase("user-1", "plan-1")).thenReturn(
                PurchaseCheckoutResponse.builder().transactionId("txn-1").redirectUrl("https://checkout.example/pay").build());

        mockMvc.perform(post("/api/v1/matrimony/subscriptions/purchase/plan-1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionId").value("txn-1"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void confirmReturnsConflictWhenPaymentNotYetSucceeded() throws Exception {
        when(subscriptionService.confirmPurchase("user-1", "txn-1")).thenThrow(new PaymentNotSucceededException());

        mockMvc.perform(post("/api/v1/matrimony/subscriptions/confirm/txn-1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("PAYMENT_NOT_SUCCEEDED"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void getMySubscriptionReturnsNoContentWhenNoneActive() throws Exception {
        when(subscriptionService.getMyCurrentSubscription("user-1")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/matrimony/subscriptions/me"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "user-1")
    void getMySubscriptionReturnsTheActiveSubscription() throws Exception {
        when(subscriptionService.getMyCurrentSubscription("user-1")).thenReturn(Optional.of(
                SubscriptionResponse.builder().id("sub-1").status(DomainEnums.SubscriptionStatus.ACTIVE).build()));

        mockMvc.perform(get("/api/v1/matrimony/subscriptions/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("sub-1"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void cancelReturnsNotFoundWhenNoActiveSubscription() throws Exception {
        when(subscriptionService.cancel("user-1")).thenThrow(new SubscriptionNotFoundException());

        mockMvc.perform(post("/api/v1/matrimony/subscriptions/cancel"))
                .andExpect(status().isNotFound());
    }
}
