package com.matrimonial.api.service.config;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.OperationalSettings;
import com.matrimonial.api.dto.AccountLimitsRequest;
import com.matrimonial.api.dto.OnboardingFeeSettingsRequest;
import com.matrimonial.api.dto.ProfileModerationSettingsRequest;
import com.matrimonial.api.dto.BoostSettingsRequest;
import com.matrimonial.api.dto.InterestSettingsRequest;
import com.matrimonial.api.dto.MatchingWeightsRequest;
import com.matrimonial.api.dto.OperationalSettingsResponse;
import com.matrimonial.api.dto.PaymentGatewaySettingsRequest;
import com.matrimonial.api.dto.RateLimitSettingsRequest;
import com.matrimonial.api.exception.InvalidMatchingWeightsException;
import com.matrimonial.api.repository.OperationalSettingsRepository;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * A single app-wide row (like SecurityPolicy) holding every business tunable an ops team
 * might want to adjust without a redeploy - match-scoring weights, interest/boost rules,
 * rate limits, the active payment gateway, and a handful of account limits. Every
 * consuming service (MatchingService, InterestService, ProfileBoostService,
 * RateLimitingFilter/AuthService/PhoneVerificationService, PaymentGatewayClientResolver,
 * ProfilePhotoService, MatchDigestService) reads live from here via the plain accessor
 * methods below instead of a static @ConfigurationProperties bean - same "getOrCreateDefault,
 * never a scheduled sync" shape as SecurityPolicyService.
 */
@Service
@RequiredArgsConstructor
public class OperationalSettingsService {

    public static final String SINGLETON_ID = SettingsConstants.SINGLETON_ID;

    private final OperationalSettingsRepository operationalSettingsRepository;
    private final RateLimiterService rateLimiterService;

    public OperationalSettingsResponse getSettings() {
        return toResponse(getOrCreateDefault());
    }

    public OperationalSettingsResponse updateMatchingWeights(MatchingWeightsRequest request, String updatedByUserId) {
        double sum = request.getWeightAge() + request.getWeightLocation() + request.getWeightCommunity()
                + request.getWeightEducationProfession() + request.getWeightHeight()
                + request.getWeightMaritalStatus() + request.getWeightIncome();
        if (Math.abs(sum - 1.0) > 0.001) {
            throw new InvalidMatchingWeightsException();
        }

        OperationalSettings settings = getOrCreateDefault();
        settings.setMatchWeightAge(request.getWeightAge());
        settings.setMatchWeightLocation(request.getWeightLocation());
        settings.setMatchWeightCommunity(request.getWeightCommunity());
        settings.setMatchWeightEducationProfession(request.getWeightEducationProfession());
        settings.setMatchWeightHeight(request.getWeightHeight());
        settings.setMatchWeightMaritalStatus(request.getWeightMaritalStatus());
        settings.setMatchWeightIncome(request.getWeightIncome());
        settings.setMatchTopN(request.getTopN());
        settings.setMatchCandidatePoolSize(request.getCandidatePoolSize());
        return toResponse(save(settings, updatedByUserId));
    }

    public OperationalSettingsResponse updateInterestSettings(InterestSettingsRequest request, String updatedByUserId) {
        OperationalSettings settings = getOrCreateDefault();
        settings.setInterestResendCooldownDays(request.getResendCooldownDays());
        settings.setInterestFreeDailyLimit(request.getFreeDailyLimit());
        return toResponse(save(settings, updatedByUserId));
    }

    public OperationalSettingsResponse updateBoostSettings(BoostSettingsRequest request, String updatedByUserId) {
        OperationalSettings settings = getOrCreateDefault();
        settings.setBoostDurationHours(request.getDurationHours());
        return toResponse(save(settings, updatedByUserId));
    }

    /** Also clears every tracked rate-limit bucket, since an already-created bucket otherwise keeps its old capacity for its lifetime. */
    public OperationalSettingsResponse updateRateLimitSettings(RateLimitSettingsRequest request, String updatedByUserId) {
        OperationalSettings settings = getOrCreateDefault();
        settings.setRateLimitRegisterIpCapacity(request.getRegisterIpCapacity());
        settings.setRateLimitRegisterIpWindowMinutes(request.getRegisterIpWindowMinutes());
        settings.setRateLimitRegisterEmailCapacity(request.getRegisterEmailCapacity());
        settings.setRateLimitRegisterEmailWindowMinutes(request.getRegisterEmailWindowMinutes());
        settings.setRateLimitLoginIpCapacity(request.getLoginIpCapacity());
        settings.setRateLimitLoginIpWindowMinutes(request.getLoginIpWindowMinutes());
        settings.setRateLimitLoginEmailCapacity(request.getLoginEmailCapacity());
        settings.setRateLimitLoginEmailWindowMinutes(request.getLoginEmailWindowMinutes());
        settings.setRateLimitPhoneOtpCapacity(request.getPhoneOtpCapacity());
        settings.setRateLimitPhoneOtpWindowMinutes(request.getPhoneOtpWindowMinutes());
        OperationalSettingsResponse response = toResponse(save(settings, updatedByUserId));
        rateLimiterService.resetAll();
        return response;
    }

    public OperationalSettingsResponse updatePaymentGatewaySettings(PaymentGatewaySettingsRequest request, String updatedByUserId) {
        OperationalSettings settings = getOrCreateDefault();
        settings.setActivePaymentGatewayProvider(request.getActiveProvider());
        return toResponse(save(settings, updatedByUserId));
    }

    public OperationalSettingsResponse updateAccountLimits(AccountLimitsRequest request, String updatedByUserId) {
        OperationalSettings settings = getOrCreateDefault();
        settings.setPhoneOtpExpiryMinutes(request.getPhoneOtpExpiryMinutes());
        settings.setMaxPhotoSizeBytes(request.getMaxPhotoSizeBytes());
        settings.setMaxPhotosPerProfile(request.getMaxPhotosPerProfile());
        settings.setMaxProfilesPerDigestRun(request.getMaxProfilesPerDigestRun());
        return toResponse(save(settings, updatedByUserId));
    }

    public OperationalSettingsResponse updateProfileModerationSettings(ProfileModerationSettingsRequest request,
                                                                        String updatedByUserId) {
        OperationalSettings settings = getOrCreateDefault();
        settings.setAutoApproveProfiles(request.getAutoApproveProfiles());
        return toResponse(save(settings, updatedByUserId));
    }

    public OperationalSettingsResponse updateOnboardingFeeSettings(OnboardingFeeSettingsRequest request,
                                                                    String updatedByUserId) {
        OperationalSettings settings = getOrCreateDefault();
        settings.setOnboardingFeeAmount(request.getAmount().value());
        settings.setOnboardingFeeCurrency(request.getAmount().code());
        settings.setAgentReferralRewardCredits(request.getAgentReferralRewardCredits());
        settings.setCustomerReferralRewardCredits(request.getCustomerReferralRewardCredits());
        return toResponse(save(settings, updatedByUserId));
    }

    // --- Live accessors for consuming services ---

    /** What onboarding a customer costs - zero until an operator sets it, including on rows saved before the setting existed. */
    public java.math.BigDecimal onboardingFeeAmount() {
        return orZero(getOrCreateDefault().getOnboardingFeeAmount());
    }

    /** Credits an agent earns per activated referral - defaults to 1 on rows saved before this was configurable. */
    public int agentReferralRewardCredits() {
        Integer value = getOrCreateDefault().getAgentReferralRewardCredits();
        return value != null ? value : 1;
    }

    /** Credits a referring customer earns per activated referral - zero (no reward) until an operator sets it. */
    public int customerReferralRewardCredits() {
        Integer value = getOrCreateDefault().getCustomerReferralRewardCredits();
        return value != null ? value : 0;
    }

    public String onboardingFeeCurrency() {
        return currencyOrDefault(getOrCreateDefault().getOnboardingFeeCurrency());
    }

    private static java.math.BigDecimal orZero(java.math.BigDecimal value) {
        return value != null ? value : java.math.BigDecimal.ZERO;
    }

    private static String currencyOrDefault(String value) {
        return value != null && !value.isBlank() ? value : "INR";
    }

    public double weightAge() {
        return getOrCreateDefault().getMatchWeightAge();
    }

    public double weightLocation() {
        return getOrCreateDefault().getMatchWeightLocation();
    }

    public double weightCommunity() {
        return getOrCreateDefault().getMatchWeightCommunity();
    }

    public double weightEducationProfession() {
        return getOrCreateDefault().getMatchWeightEducationProfession();
    }

    public double weightHeight() {
        return getOrCreateDefault().getMatchWeightHeight();
    }

    public double weightMaritalStatus() {
        return getOrCreateDefault().getMatchWeightMaritalStatus();
    }

    public double weightIncome() {
        return getOrCreateDefault().getMatchWeightIncome();
    }

    public int matchTopN() {
        return getOrCreateDefault().getMatchTopN();
    }

    public int matchCandidatePoolSize() {
        return getOrCreateDefault().getMatchCandidatePoolSize();
    }

    public int interestResendCooldownDays() {
        return getOrCreateDefault().getInterestResendCooldownDays();
    }

    public int interestFreeDailyLimit() {
        return getOrCreateDefault().getInterestFreeDailyLimit();
    }

    public int boostDurationHours() {
        return getOrCreateDefault().getBoostDurationHours();
    }

    public int registerIpCapacity() {
        return getOrCreateDefault().getRateLimitRegisterIpCapacity();
    }

    public int registerIpWindowMinutes() {
        return getOrCreateDefault().getRateLimitRegisterIpWindowMinutes();
    }

    public int registerEmailCapacity() {
        return getOrCreateDefault().getRateLimitRegisterEmailCapacity();
    }

    public int registerEmailWindowMinutes() {
        return getOrCreateDefault().getRateLimitRegisterEmailWindowMinutes();
    }

    public int loginIpCapacity() {
        return getOrCreateDefault().getRateLimitLoginIpCapacity();
    }

    public int loginIpWindowMinutes() {
        return getOrCreateDefault().getRateLimitLoginIpWindowMinutes();
    }

    public int loginEmailCapacity() {
        return getOrCreateDefault().getRateLimitLoginEmailCapacity();
    }

    public int loginEmailWindowMinutes() {
        return getOrCreateDefault().getRateLimitLoginEmailWindowMinutes();
    }

    public int phoneOtpCapacity() {
        return getOrCreateDefault().getRateLimitPhoneOtpCapacity();
    }

    public int phoneOtpWindowMinutes() {
        return getOrCreateDefault().getRateLimitPhoneOtpWindowMinutes();
    }

    public DomainEnums.PaymentGatewayType activePaymentGatewayProvider() {
        return getOrCreateDefault().getActivePaymentGatewayProvider();
    }

    public int phoneOtpExpiryMinutes() {
        return getOrCreateDefault().getPhoneOtpExpiryMinutes();
    }

    public long maxPhotoSizeBytes() {
        return getOrCreateDefault().getMaxPhotoSizeBytes();
    }

    public int maxPhotosPerProfile() {
        return getOrCreateDefault().getMaxPhotosPerProfile();
    }

    public int maxProfilesPerDigestRun() {
        return getOrCreateDefault().getMaxProfilesPerDigestRun();
    }

    /** See OperationalSettings.autoApproveProfiles - false unless an operator turns it on. */
    public boolean autoApproveProfiles() {
        return getOrCreateDefault().isAutoApproveProfiles();
    }

    private OperationalSettings save(OperationalSettings settings, String updatedByUserId) {
        settings.setUpdatedAt(Instant.now());
        settings.setUpdatedByUserId(updatedByUserId);
        return operationalSettingsRepository.save(settings);
    }

    /**
     * Returns an in-memory default without persisting it (same as SecurityPolicyService's
     * own getOrCreateDefault) - a plain accessor call shouldn't have the side effect of
     * writing a row; only an actual update ever calls save(). Seed values match this app's
     * original production-sane static defaults (the ones documented in each now-superseded
     * @ConfigurationProperties class), not any dev-relaxed application.properties override
     * that existed only to make local manual testing convenient.
     */
    private OperationalSettings getOrCreateDefault() {
        return operationalSettingsRepository.findById(SINGLETON_ID).orElseGet(() ->
                OperationalSettings.builder()
                        .id(SINGLETON_ID)
                        .matchWeightAge(0.25)
                        .matchWeightLocation(0.20)
                        .matchWeightCommunity(0.20)
                        .matchWeightEducationProfession(0.15)
                        .matchWeightHeight(0.10)
                        .matchWeightMaritalStatus(0.05)
                        .matchWeightIncome(0.05)
                        .matchTopN(10)
                        .matchCandidatePoolSize(200)
                        .interestResendCooldownDays(90)
                        .interestFreeDailyLimit(5)
                        .boostDurationHours(24)
                        .rateLimitRegisterIpCapacity(5)
                        .rateLimitRegisterIpWindowMinutes(60)
                        .rateLimitRegisterEmailCapacity(3)
                        .rateLimitRegisterEmailWindowMinutes(60)
                        .rateLimitLoginIpCapacity(10)
                        .rateLimitLoginIpWindowMinutes(15)
                        .rateLimitLoginEmailCapacity(5)
                        .rateLimitLoginEmailWindowMinutes(15)
                        .rateLimitPhoneOtpCapacity(5)
                        .rateLimitPhoneOtpWindowMinutes(60)
                        .activePaymentGatewayProvider(DomainEnums.PaymentGatewayType.DEV_LOGGING)
                        .phoneOtpExpiryMinutes(5)
                        .maxPhotoSizeBytes(5L * 1024 * 1024)
                        .maxPhotosPerProfile(6)
                        .maxProfilesPerDigestRun(10_000)
                        .autoApproveProfiles(false)
                        .onboardingFeeAmount(java.math.BigDecimal.ZERO)
                        .onboardingFeeCurrency("INR")
                        .agentReferralRewardCredits(1)
                        .customerReferralRewardCredits(0)
                        .updatedAt(Instant.now())
                        .build());
    }

    private OperationalSettingsResponse toResponse(OperationalSettings settings) {
        return OperationalSettingsResponse.builder()
                .matchWeightAge(settings.getMatchWeightAge())
                .matchWeightLocation(settings.getMatchWeightLocation())
                .matchWeightCommunity(settings.getMatchWeightCommunity())
                .matchWeightEducationProfession(settings.getMatchWeightEducationProfession())
                .matchWeightHeight(settings.getMatchWeightHeight())
                .matchWeightMaritalStatus(settings.getMatchWeightMaritalStatus())
                .matchWeightIncome(settings.getMatchWeightIncome())
                .matchTopN(settings.getMatchTopN())
                .matchCandidatePoolSize(settings.getMatchCandidatePoolSize())
                .interestResendCooldownDays(settings.getInterestResendCooldownDays())
                .interestFreeDailyLimit(settings.getInterestFreeDailyLimit())
                .boostDurationHours(settings.getBoostDurationHours())
                .rateLimitRegisterIpCapacity(settings.getRateLimitRegisterIpCapacity())
                .rateLimitRegisterIpWindowMinutes(settings.getRateLimitRegisterIpWindowMinutes())
                .rateLimitRegisterEmailCapacity(settings.getRateLimitRegisterEmailCapacity())
                .rateLimitRegisterEmailWindowMinutes(settings.getRateLimitRegisterEmailWindowMinutes())
                .rateLimitLoginIpCapacity(settings.getRateLimitLoginIpCapacity())
                .rateLimitLoginIpWindowMinutes(settings.getRateLimitLoginIpWindowMinutes())
                .rateLimitLoginEmailCapacity(settings.getRateLimitLoginEmailCapacity())
                .rateLimitLoginEmailWindowMinutes(settings.getRateLimitLoginEmailWindowMinutes())
                .rateLimitPhoneOtpCapacity(settings.getRateLimitPhoneOtpCapacity())
                .rateLimitPhoneOtpWindowMinutes(settings.getRateLimitPhoneOtpWindowMinutes())
                .activePaymentGatewayProvider(settings.getActivePaymentGatewayProvider())
                .phoneOtpExpiryMinutes(settings.getPhoneOtpExpiryMinutes())
                .maxPhotoSizeBytes(settings.getMaxPhotoSizeBytes())
                .maxPhotosPerProfile(settings.getMaxPhotosPerProfile())
                .maxProfilesPerDigestRun(settings.getMaxProfilesPerDigestRun())
                .autoApproveProfiles(settings.isAutoApproveProfiles())
                .onboardingFeeAmount(Money.of(orZero(settings.getOnboardingFeeAmount()), currencyOrDefault(settings.getOnboardingFeeCurrency())))
                .agentReferralRewardCredits(settings.getAgentReferralRewardCredits() != null ? settings.getAgentReferralRewardCredits() : 1)
                .customerReferralRewardCredits(settings.getCustomerReferralRewardCredits() != null ? settings.getCustomerReferralRewardCredits() : 0)
                .updatedAt(settings.getUpdatedAt())
                .updatedByUserId(settings.getUpdatedByUserId())
                .build();
    }
}
