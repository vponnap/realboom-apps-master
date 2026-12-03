package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.util.MoneyBounds;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;


/** Ops-only, English-only validation messages - same deliberate scope boundary as CreateSubscriptionPlanRequest. */
@Data
public class CreateCreditPackRequest {

    @NotBlank(message = "name is required")
    private String name;

    @NotNull(message = "creditType is required")
    private DomainEnums.CreditType creditType;

    @Positive(message = "creditAmount must be positive")
    private int creditAmount;

    /** Price {code, value}; the currency is inside (the separate currency field is gone). */
    @NotNull(message = "price is required")
    @MoneyBounds(min = "0.01", message = "price must be greater than zero")
    private Money price;
}
