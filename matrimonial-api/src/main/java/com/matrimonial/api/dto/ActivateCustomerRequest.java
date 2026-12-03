package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.util.MoneyBounds;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Activating a customer after their offline payment. The credits are optional so Ops can
 * activate and grant in one step, or activate now and grant separately; both fields must be
 * sent together or not at all (enforced in CustomerActivationService).
 */
@Data
public class ActivateCustomerRequest {

    /** Payment reference / confirmation note - mandatory, since there is no gateway record to point at. */
    @NotBlank
    @Size(max = 1000)
    private String paymentReference;

    /**
     * What Ops actually received. Optional: left blank, the configured onboarding fee (or the amount the
     * agent recorded) is what gets settled.
     */
    @MoneyBounds(min = "0", max = "10000000")
    private Money amountReceived;

    /**
     * The subscription plan the customer bought (Silver, Gold, Platinum...). When given, the amount settled is that plan's
     * price (never what the browser sends) and a subscription for the plan's duration starts with the activation.
     */
    @Size(max = 64)
    private String planId;

    private DomainEnums.CreditType creditType;

    @Min(1)
    @Max(1000)
    private Integer creditAmount;
}
