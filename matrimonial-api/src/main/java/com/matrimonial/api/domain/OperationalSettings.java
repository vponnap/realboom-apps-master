package com.matrimonial.api.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A single, app-wide row (like SecurityPolicy) - every business tunable an ops team
 * might want to adjust without a redeploy: match-scoring weights, interest/boost/rate-limit
 * rules, the active payment gateway, and a handful of account limits. See
 * OperationalSettingsService for the accessor methods every consuming service reads live
 * from this row instead of a static @ConfigurationProperties bean.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OperationalSettings {
    private String id;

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

    /**
     * When true, a newly created profile is APPROVED immediately instead of waiting in the
     * ops review queue. Off by default, which is the safe setting: the review gate is the
     * only thing standing between an unvetted profile and every customer's search results.
     * Intended for non-production environments (and for an operator who has consciously
     * decided to moderate after the fact rather than before).
     */
    private boolean autoApproveProfiles;

    /** What it costs to onboard a customer, collected offline. Null on rows saved before this existed (read as zero / INR). */
    private java.math.BigDecimal onboardingFeeAmount;
    private String onboardingFeeCurrency;

    /** Credits an agent earns per referred customer once Ops activates them. Null on older rows (read as 1). */
    private Integer agentReferralRewardCredits;

    /** Credits a referring customer earns per referred customer once Ops activates them. Null on older rows (read as 0 - no reward). */
    private Integer customerReferralRewardCredits;

    private Instant updatedAt;
    private String updatedByUserId;
}
