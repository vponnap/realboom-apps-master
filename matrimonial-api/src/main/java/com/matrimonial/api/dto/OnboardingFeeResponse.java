package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * What the agent's Add customer screen needs to know: the configured fee, the plans the amount can follow, and the
 * deployment's onboarding policy (which offline modes are open, whether consent or a plan is required, whether Ops
 * approve afterwards). The amount actually charged is always decided by the server.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OnboardingFeeResponse {
    private Money amount;
    private List<PlanOption> plans = List.of();
    private List<String> paymentModes = List.of();
    private boolean consentRequired;
    private boolean planRequired;
    private boolean approvalRequired;

    /** A plan the customer can choose; its price is the amount to collect. */
    public record PlanOption(String id, String name, Money price, int durationDays) {
    }
}
