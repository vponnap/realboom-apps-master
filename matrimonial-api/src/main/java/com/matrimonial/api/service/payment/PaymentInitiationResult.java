package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;

import java.util.Map;

/** The persisted transaction plus the ephemeral checkout info (redirect/form fields/client-SDK params) needed to hand the customer off to the gateway - the latter is never stored, only the reference is. */
public record PaymentInitiationResult(PaymentTransaction transaction, String redirectUrl, Map<String, String> formFields,
                                       Map<String, String> clientParams, DomainEnums.CheckoutCompletionMode completionMode) {
}
