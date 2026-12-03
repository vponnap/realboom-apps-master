package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.util.MoneyBounds;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;


/** The fee collected offline when a customer is onboarded. Zero means onboarding is free. */
@Data
public class OnboardingFeeSettingsRequest {

    @NotNull
    @MoneyBounds(min = "0", max = "10000000")
    private Money amount;

    /** Credits an agent earns per referred customer once Ops activates them. */
    @NotNull
    @Min(0)
    @Max(1000)
    private Integer agentReferralRewardCredits;

    /** Credits a referring customer earns per referred customer once Ops activates them. */
    @NotNull
    @Min(0)
    @Max(1000)
    private Integer customerReferralRewardCredits;
}
