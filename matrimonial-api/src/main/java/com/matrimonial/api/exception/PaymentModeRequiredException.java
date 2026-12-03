package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The agent says the onboarding fee was collected but not how, so the payment cannot be recorded. */
public class PaymentModeRequiredException extends ApiException {
    public PaymentModeRequiredException() {
        super(HttpStatus.BAD_REQUEST, "PAYMENT_MODE_REQUIRED",
                "Choose how the onboarding fee was collected (cash, UPI, bank transfer, cheque or other)");
    }
}
