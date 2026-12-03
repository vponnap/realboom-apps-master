package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/** One row of the Ops activation queue - the customer plus enough profile context to recognise who they are on a phone call. */
@Data
@Builder
public class PendingCustomerResponse {
    private String userId;
    private String email;
    private String phoneNumber;
    private Instant registeredAt;
    /** Null until the customer has created a profile - credits can't be granted before then. */
    private String profileId;
    private String fullName;

    /** How the account came to exist: SELF (signed up), AGENT or OPS. */
    private com.matrimonial.api.domain.DomainEnums.RegistrationSource registrationSource;

    /** What onboarding is configured to cost - the amount Ops should expect. */
    private Money onboardingFeeAmount;

    /** Set when an agent has already collected the fee: how much, and the mode/reference they recorded. */
    private Money collectedAmount;
    private String collectedDetails;
}
