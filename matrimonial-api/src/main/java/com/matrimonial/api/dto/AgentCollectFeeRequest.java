package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * An agent collecting the onboarding fee later, from a customer they added who is still awaiting payment. The amount is
 * never sent: it is the chosen plan's price (or the configured onboarding fee), exactly as when adding a customer.
 */
@Data
public class AgentCollectFeeRequest {

    /** The plan the customer chose; the amount is that plan's price. */
    @Size(max = 64)
    private String planId;

    @NotNull(message = "Choose how the fee was collected")
    private DomainEnums.OfflinePaymentMode paymentMode;

    @Size(max = 200)
    private String paymentReference;

    /** The agent's consent that they collected the amount (required unless the deployment switches that off). */
    private boolean consentCollected;
}
