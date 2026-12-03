package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AgentCustomerResponse {
    private String userId;
    private String email;
    private String profileId;
    private DomainEnums.AccountStatus accountStatus;
    /** Null when no fee was recorded (free onboarding, or the agent has not collected it yet). */
    private Money feeRecorded;
}
