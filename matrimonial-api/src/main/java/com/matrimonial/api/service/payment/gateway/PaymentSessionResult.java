package com.matrimonial.api.service.payment.gateway;

import java.util.Map;

/**
 * What the client needs to finish paying.
 *
 * @param gatewayReference Rider_PaymentService's payment id, stored on the PaymentTransaction for later status checks
 * @param redirectUrl      hosted checkout page (or the form target when formFields is set); null when there is none
 * @param formFields       auto-submitted checkout form fields for a form-post gateway
 * @param clientParams     publishable values for a client-SDK checkout widget (key id, order id, amount, currency)
 */
public record PaymentSessionResult(String gatewayReference, String redirectUrl, Map<String, String> formFields,
                                   Map<String, String> clientParams) {

    public static PaymentSessionResult redirect(String gatewayReference, String redirectUrl) {
        return new PaymentSessionResult(gatewayReference, redirectUrl, null, null);
    }
}
