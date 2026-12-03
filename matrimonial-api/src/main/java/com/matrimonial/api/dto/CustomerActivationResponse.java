package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class CustomerActivationResponse {
    private String userId;
    private DomainEnums.AccountStatus accountStatus;
    /** Null when no credits were granted as part of the activation. */
    private CreditBalanceResponse creditBalance;
    /** The plan the customer was activated on; null when no plan was chosen. */
    private String planName;
    /** When that plan ends; null when no plan was chosen. */
    private java.time.Instant planExpiresAt;
}
