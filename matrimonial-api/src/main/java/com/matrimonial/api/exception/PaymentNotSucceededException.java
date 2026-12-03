package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** Thrown when confirming a purchase whose payment hasn't reached SUCCEEDED yet - the client should check back later or retry checkout, not treat it as a hard failure. */
public class PaymentNotSucceededException extends ApiException {
    public PaymentNotSucceededException() {
        super(HttpStatus.CONFLICT, "PAYMENT_NOT_SUCCEEDED", "This payment has not succeeded yet");
    }
}
