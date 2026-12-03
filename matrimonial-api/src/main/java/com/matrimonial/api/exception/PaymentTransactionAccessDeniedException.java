package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class PaymentTransactionAccessDeniedException extends ApiException {
    public PaymentTransactionAccessDeniedException() {
        super(HttpStatus.FORBIDDEN, "PAYMENT_TRANSACTION_ACCESS_DENIED", "This payment transaction does not belong to you");
    }
}
