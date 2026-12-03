package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.OperationalSettings;
import org.springframework.stereotype.Component;

@Component
class OperationalSettingsEntityMapper {

    OperationalSettingsEntity toEntity(OperationalSettings settings) {
        if (settings == null) {
            return null;
        }
        return OperationalSettingsEntity.builder()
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

    OperationalSettings toDomain(OperationalSettingsEntity entity) {
        if (entity == null) {
            return null;
        }
        return OperationalSettings.builder()
                .id(entity.getId())
                .matchWeightAge(entity.getMatchWeightAge())
                .matchWeightLocation(entity.getMatchWeightLocation())
                .matchWeightCommunity(entity.getMatchWeightCommunity())
                .matchWeightEducationProfession(entity.getMatchWeightEducationProfession())
                .matchWeightHeight(entity.getMatchWeightHeight())
                .matchWeightMaritalStatus(entity.getMatchWeightMaritalStatus())
                .matchWeightIncome(entity.getMatchWeightIncome())
                .matchTopN(entity.getMatchTopN())
                .matchCandidatePoolSize(entity.getMatchCandidatePoolSize())
                .interestResendCooldownDays(entity.getInterestResendCooldownDays())
                .interestFreeDailyLimit(entity.getInterestFreeDailyLimit())
                .boostDurationHours(entity.getBoostDurationHours())
                .rateLimitRegisterIpCapacity(entity.getRateLimitRegisterIpCapacity())
                .rateLimitRegisterIpWindowMinutes(entity.getRateLimitRegisterIpWindowMinutes())
                .rateLimitRegisterEmailCapacity(entity.getRateLimitRegisterEmailCapacity())
                .rateLimitRegisterEmailWindowMinutes(entity.getRateLimitRegisterEmailWindowMinutes())
                .rateLimitLoginIpCapacity(entity.getRateLimitLoginIpCapacity())
                .rateLimitLoginIpWindowMinutes(entity.getRateLimitLoginIpWindowMinutes())
                .rateLimitLoginEmailCapacity(entity.getRateLimitLoginEmailCapacity())
                .rateLimitLoginEmailWindowMinutes(entity.getRateLimitLoginEmailWindowMinutes())
                .rateLimitPhoneOtpCapacity(entity.getRateLimitPhoneOtpCapacity())
                .rateLimitPhoneOtpWindowMinutes(entity.getRateLimitPhoneOtpWindowMinutes())
                .activePaymentGatewayProvider(entity.getActivePaymentGatewayProvider())
                .phoneOtpExpiryMinutes(entity.getPhoneOtpExpiryMinutes())
                .maxPhotoSizeBytes(entity.getMaxPhotoSizeBytes())
                .maxPhotosPerProfile(entity.getMaxPhotosPerProfile())
                .maxProfilesPerDigestRun(entity.getMaxProfilesPerDigestRun())
                .autoApproveProfiles(entity.isAutoApproveProfiles())
                .onboardingFeeAmount(entity.getOnboardingFeeAmount())
                .onboardingFeeCurrency(entity.getOnboardingFeeCurrency())
                .agentReferralRewardCredits(entity.getAgentReferralRewardCredits())
                .customerReferralRewardCredits(entity.getCustomerReferralRewardCredits())
                .updatedAt(entity.getUpdatedAt())
                .updatedByUserId(entity.getUpdatedByUserId())
                .build();
    }
}
