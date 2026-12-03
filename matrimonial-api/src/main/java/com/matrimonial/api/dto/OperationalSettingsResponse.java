package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class OperationalSettingsResponse {
    private double matchWeightAge;
    private double matchWeightLocation;
    private double matchWeightCommunity;
    private double matchWeightEducationProfession;
    private double matchWeightHeight;
    private double matchWeightMaritalStatus;
    private double matchWeightIncome;
    private int matchTopN;
    private int matchCandidatePoolSize;

    private int interestResendCooldownDays;
    private int interestFreeDailyLimit;

    private int boostDurationHours;

    private int rateLimitRegisterIpCapacity;
    private int rateLimitRegisterIpWindowMinutes;
    private int rateLimitRegisterEmailCapacity;
    private int rateLimitRegisterEmailWindowMinutes;
    private int rateLimitLoginIpCapacity;
    private int rateLimitLoginIpWindowMinutes;
    private int rateLimitLoginEmailCapacity;
    private int rateLimitLoginEmailWindowMinutes;
    private int rateLimitPhoneOtpCapacity;
    private int rateLimitPhoneOtpWindowMinutes;

    private DomainEnums.PaymentGatewayType activePaymentGatewayProvider;

    private int phoneOtpExpiryMinutes;
    private long maxPhotoSizeBytes;
    private int maxPhotosPerProfile;
    private int maxProfilesPerDigestRun;

    /** See OperationalSettings.autoApproveProfiles. */
    private boolean autoApproveProfiles;

    private Money onboardingFeeAmount;
    private int agentReferralRewardCredits;
    private int customerReferralRewardCredits;

    private Instant updatedAt;
    private String updatedByUserId;
}
