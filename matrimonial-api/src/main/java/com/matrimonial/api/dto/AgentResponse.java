package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class AgentResponse {
    private String userId;
    private String email;
    private DomainEnums.AccountStatus accountStatus;
    /** What a customer enters as their referral code at registration to be credited to this agent. */
    private String referralCode;
    private int totalReferrals;
    /** Referrals whose customer has been activated, i.e. that earned the agent credits. */
    private int rewardedReferrals;
    private int totalCreditsEarned;
    private Instant createdAt;
}
