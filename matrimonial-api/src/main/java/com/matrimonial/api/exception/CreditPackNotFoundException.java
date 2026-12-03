package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class CreditPackNotFoundException extends ApiException {
    public CreditPackNotFoundException() {
        super(HttpStatus.NOT_FOUND, "CREDIT_PACK_NOT_FOUND", "Credit pack not found");
    }
}
