package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** One refund per payment - see Refund. A second attempt is refused rather than stacked. */
public class RefundAlreadyIssuedException extends ApiException {
    public RefundAlreadyIssuedException() {
        super(HttpStatus.CONFLICT, "REFUND_ALREADY_ISSUED", "This payment has already been refunded");
    }
}
