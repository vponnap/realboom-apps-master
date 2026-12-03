package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class CannotDeactivateSelfException extends ApiException {
    public CannotDeactivateSelfException() {
        super(HttpStatus.BAD_REQUEST, "CANNOT_DEACTIVATE_SELF", "You cannot deactivate your own account");
    }
}
