package com.matrimonial.api.controller.settings;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.AccountLimitsRequest;
import com.matrimonial.api.dto.BoostSettingsRequest;
import com.matrimonial.api.dto.InterestSettingsRequest;
import com.matrimonial.api.dto.MatchingWeightsRequest;
import com.matrimonial.api.dto.OperationalSettingsResponse;
import com.matrimonial.api.dto.PaymentGatewaySettingsRequest;
import com.matrimonial.api.dto.RateLimitSettingsRequest;
import com.matrimonial.api.exception.InvalidMatchingWeightsException;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OperationalSettingsController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OperationalSettingsControllerTest {

    @MockBean
    private OperationalSettingsService operationalSettingsService;

    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void getSettingsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/settings"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void getSettingsReturnsCurrentSettings() throws Exception {
        when(operationalSettingsService.getSettings()).thenReturn(
                OperationalSettingsResponse.builder().matchWeightAge(0.25).matchTopN(10).interestFreeDailyLimit(5).build());

        mockMvc.perform(get("/api/v1/matrimony/ops/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchWeightAge").value(0.25))
                .andExpect(jsonPath("$.matchTopN").value(10));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updateMatchingWeightsReturnsBadRequestWhenWeightsDoNotSumToOne() throws Exception {
        MatchingWeightsRequest request = new MatchingWeightsRequest();
        request.setWeightAge(0.5);
        request.setWeightLocation(0.5);
        request.setWeightCommunity(0.5);
        request.setWeightEducationProfession(0.0);
        request.setWeightHeight(0.0);
        request.setWeightMaritalStatus(0.0);
        request.setWeightIncome(0.0);
        request.setTopN(10);
        request.setCandidatePoolSize(200);

        when(operationalSettingsService.updateMatchingWeights(any(MatchingWeightsRequest.class), eq("ops-1")))
                .thenThrow(new InvalidMatchingWeightsException());

        mockMvc.perform(put("/api/v1/matrimony/ops/settings/matching-weights")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_MATCHING_WEIGHTS"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updateMatchingWeightsReturnsOkOnSuccess() throws Exception {
        MatchingWeightsRequest request = new MatchingWeightsRequest();
        request.setWeightAge(0.3);
        request.setWeightLocation(0.2);
        request.setWeightCommunity(0.2);
        request.setWeightEducationProfession(0.15);
        request.setWeightHeight(0.1);
        request.setWeightMaritalStatus(0.03);
        request.setWeightIncome(0.02);
        request.setTopN(10);
        request.setCandidatePoolSize(200);

        when(operationalSettingsService.updateMatchingWeights(any(MatchingWeightsRequest.class), eq("ops-1")))
                .thenReturn(OperationalSettingsResponse.builder().matchWeightAge(0.3).build());

        mockMvc.perform(put("/api/v1/matrimony/ops/settings/matching-weights")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchWeightAge").value(0.3));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updateInterestSettingsReturnsOkOnSuccess() throws Exception {
        InterestSettingsRequest request = new InterestSettingsRequest();
        request.setResendCooldownDays(30);
        request.setFreeDailyLimit(10);

        when(operationalSettingsService.updateInterestSettings(any(InterestSettingsRequest.class), eq("ops-1")))
                .thenReturn(OperationalSettingsResponse.builder().interestFreeDailyLimit(10).build());

        mockMvc.perform(put("/api/v1/matrimony/ops/settings/interest")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interestFreeDailyLimit").value(10));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updateBoostSettingsReturnsOkOnSuccess() throws Exception {
        BoostSettingsRequest request = new BoostSettingsRequest();
        request.setDurationHours(48);

        when(operationalSettingsService.updateBoostSettings(any(BoostSettingsRequest.class), eq("ops-1")))
                .thenReturn(OperationalSettingsResponse.builder().boostDurationHours(48).build());

        mockMvc.perform(put("/api/v1/matrimony/ops/settings/boost")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boostDurationHours").value(48));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updateRateLimitSettingsReturnsOkOnSuccess() throws Exception {
        RateLimitSettingsRequest request = new RateLimitSettingsRequest();
        request.setRegisterIpCapacity(5);
        request.setRegisterIpWindowMinutes(60);
        request.setRegisterEmailCapacity(3);
        request.setRegisterEmailWindowMinutes(60);
        request.setLoginIpCapacity(10);
        request.setLoginIpWindowMinutes(15);
        request.setLoginEmailCapacity(5);
        request.setLoginEmailWindowMinutes(15);
        request.setPhoneOtpCapacity(5);
        request.setPhoneOtpWindowMinutes(60);

        when(operationalSettingsService.updateRateLimitSettings(any(RateLimitSettingsRequest.class), eq("ops-1")))
                .thenReturn(OperationalSettingsResponse.builder().rateLimitLoginIpCapacity(10).build());

        mockMvc.perform(put("/api/v1/matrimony/ops/settings/rate-limits")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rateLimitLoginIpCapacity").value(10));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updatePaymentGatewaySettingsReturnsOkOnSuccess() throws Exception {
        PaymentGatewaySettingsRequest request = new PaymentGatewaySettingsRequest();
        request.setActiveProvider(DomainEnums.PaymentGatewayType.RAZORPAY);

        when(operationalSettingsService.updatePaymentGatewaySettings(any(PaymentGatewaySettingsRequest.class), eq("ops-1")))
                .thenReturn(OperationalSettingsResponse.builder().activePaymentGatewayProvider(DomainEnums.PaymentGatewayType.RAZORPAY).build());

        mockMvc.perform(put("/api/v1/matrimony/ops/settings/payment-gateway")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activePaymentGatewayProvider").value("RAZORPAY"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void updateAccountLimitsReturnsOkOnSuccess() throws Exception {
        AccountLimitsRequest request = new AccountLimitsRequest();
        request.setPhoneOtpExpiryMinutes(10);
        request.setMaxPhotoSizeBytes(10L * 1024 * 1024);
        request.setMaxPhotosPerProfile(8);
        request.setMaxProfilesPerDigestRun(5000);

        when(operationalSettingsService.updateAccountLimits(any(AccountLimitsRequest.class), eq("ops-1")))
                .thenReturn(OperationalSettingsResponse.builder().maxPhotosPerProfile(8).build());

        mockMvc.perform(put("/api/v1/matrimony/ops/settings/account-limits")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxPhotosPerProfile").value(8));
    }
}
