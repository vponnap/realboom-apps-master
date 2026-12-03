package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class AccountNotActivatedException extends ApiException {
    public AccountNotActivatedException() {
        super(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVATED",
                "Your account is not activated yet. Please contact our team to complete payment and activate it.");
    }
}
