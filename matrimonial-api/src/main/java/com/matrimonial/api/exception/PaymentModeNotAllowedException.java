package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The agent chose an offline payment mode this deployment has not enabled (see app.agent-onboarding.offline-payment-modes). */
public class PaymentModeNotAllowedException extends ApiException {
    public PaymentModeNotAllowedException() {
        super(HttpStatus.BAD_REQUEST, "PAYMENT_MODE_NOT_ALLOWED", "This payment mode is not available for onboarding");
    }
}
