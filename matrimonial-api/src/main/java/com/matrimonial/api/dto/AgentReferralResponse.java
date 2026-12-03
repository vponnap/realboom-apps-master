package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class AgentReferralResponse {
    private String referredUserId;
    /** The customer's profile; null until one is filed. Needed to work with the customer in the franchise flow. */
    private String profileId;
    private String email;
    private String fullName;
    private DomainEnums.AccountStatus accountStatus;
    /** Null until the customer is activated by Ops. */
    private Integer rewardCredits;
    private Instant createdAt;
}
