package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** Guards the manual-override escape hatch - see OpsPaymentService.overrideStatus. */
public class InvalidPaymentStatusOverrideException extends ApiException {
    public InvalidPaymentStatusOverrideException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_STATUS_OVERRIDE", message);
    }
}
