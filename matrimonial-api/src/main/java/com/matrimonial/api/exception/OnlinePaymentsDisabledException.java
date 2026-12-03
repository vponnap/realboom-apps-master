package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class OnlinePaymentsDisabledException extends ApiException {
    public OnlinePaymentsDisabledException() {
        super(HttpStatus.FORBIDDEN, "ONLINE_PAYMENTS_DISABLED",
                "Online payments are not available right now. Please contact our team to pay and get activated.");
    }
}
