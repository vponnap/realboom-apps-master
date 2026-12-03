package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.OperationalSettings;
import com.matrimonial.api.repository.document.OperationalSettingsDocument;
import org.springframework.stereotype.Component;

@Component
public class OperationalSettingsMapper {

    public OperationalSettingsDocument toDocument(OperationalSettings settings) {
        if (settings == null) {
            return null;
        }
        return OperationalSettingsDocument.builder()
                .id(settings.getId())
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
                .onboardingFeeAmount(settings.getOnboardingFeeAmount())
                .onboardingFeeCurrency(settings.getOnboardingFeeCurrency())
                .agentReferralRewardCredits(settings.getAgentReferralRewardCredits())
                .customerReferralRewardCredits(settings.getCustomerReferralRewardCredits())
                .updatedAt(settings.getUpdatedAt())
                .updatedByUserId(settings.getUpdatedByUserId())
                .build();
    }

    public OperationalSettings toDomain(OperationalSettingsDocument document) {
        if (document == null) {
            return null;
        }
        return OperationalSettings.builder()
                .id(document.getId())
                .matchWeightAge(document.getMatchWeightAge())
                .matchWeightLocation(document.getMatchWeightLocation())
                .matchWeightCommunity(document.getMatchWeightCommunity())
                .matchWeightEducationProfession(document.getMatchWeightEducationProfession())
                .matchWeightHeight(document.getMatchWeightHeight())
                .matchWeightMaritalStatus(document.getMatchWeightMaritalStatus())
                .matchWeightIncome(document.getMatchWeightIncome())
                .matchTopN(document.getMatchTopN())
                .matchCandidatePoolSize(document.getMatchCandidatePoolSize())
                .interestResendCooldownDays(document.getInterestResendCooldownDays())
                .interestFreeDailyLimit(document.getInterestFreeDailyLimit())
                .boostDurationHours(document.getBoostDurationHours())
                .rateLimitRegisterIpCapacity(document.getRateLimitRegisterIpCapacity())
                .rateLimitRegisterIpWindowMinutes(document.getRateLimitRegisterIpWindowMinutes())
                .rateLimitRegisterEmailCapacity(document.getRateLimitRegisterEmailCapacity())
                .rateLimitRegisterEmailWindowMinutes(document.getRateLimitRegisterEmailWindowMinutes())
                .rateLimitLoginIpCapacity(document.getRateLimitLoginIpCapacity())
                .rateLimitLoginIpWindowMinutes(document.getRateLimitLoginIpWindowMinutes())
                .rateLimitLoginEmailCapacity(document.getRateLimitLoginEmailCapacity())
                .rateLimitLoginEmailWindowMinutes(document.getRateLimitLoginEmailWindowMinutes())
                .rateLimitPhoneOtpCapacity(document.getRateLimitPhoneOtpCapacity())
                .rateLimitPhoneOtpWindowMinutes(document.getRateLimitPhoneOtpWindowMinutes())
                .activePaymentGatewayProvider(document.getActivePaymentGatewayProvider())
                .phoneOtpExpiryMinutes(document.getPhoneOtpExpiryMinutes())
                .maxPhotoSizeBytes(document.getMaxPhotoSizeBytes())
                .maxPhotosPerProfile(document.getMaxPhotosPerProfile())
                .maxProfilesPerDigestRun(document.getMaxProfilesPerDigestRun())
                .autoApproveProfiles(document.isAutoApproveProfiles())
                .onboardingFeeAmount(document.getOnboardingFeeAmount())
                .onboardingFeeCurrency(document.getOnboardingFeeCurrency())
                .agentReferralRewardCredits(document.getAgentReferralRewardCredits())
                .customerReferralRewardCredits(document.getCustomerReferralRewardCredits())
                .updatedAt(document.getUpdatedAt())
                .updatedByUserId(document.getUpdatedByUserId())
                .build();
    }
}
