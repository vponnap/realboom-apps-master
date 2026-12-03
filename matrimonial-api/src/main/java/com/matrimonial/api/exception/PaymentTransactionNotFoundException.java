package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class PaymentTransactionNotFoundException extends ApiException {
    public PaymentTransactionNotFoundException() {
        super(HttpStatus.NOT_FOUND, "PAYMENT_TRANSACTION_NOT_FOUND", "Payment transaction not found");
    }
}
