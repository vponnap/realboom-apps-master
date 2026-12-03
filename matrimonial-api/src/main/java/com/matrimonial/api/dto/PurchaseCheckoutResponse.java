package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.util.Map;

/** What the client needs to complete checkout - shared by subscription and credit-pack purchases. See PaymentSessionResult for what each field means per gateway. */
@Data
@Builder
public class PurchaseCheckoutResponse {
    private String transactionId;
    private String redirectUrl;
    private Map<String, String> formFields;

    /** Publishable values a CLIENT_SDK gateway's widget needs to open (Razorpay: keyId, orderId,
     *  amountInSubunits, currency) - null for every other completion mode. Never carries a secret. */
    private Map<String, String> clientParams;

    /** Which processor produced this checkout, so the client knows which SDK the clientParams belong to. */
    private DomainEnums.PaymentGatewayType gatewayType;

    /** How the client should finish this checkout - see DomainEnums.CheckoutCompletionMode.
     *  Clients must branch on this rather than on redirectUrl being null. */
    private DomainEnums.CheckoutCompletionMode completionMode;
}
