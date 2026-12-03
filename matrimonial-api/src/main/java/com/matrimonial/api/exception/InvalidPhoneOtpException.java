package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidPhoneOtpException extends ApiException {
    public InvalidPhoneOtpException() {
        super(HttpStatus.BAD_REQUEST, "INVALID_PHONE_OTP", "Invalid or expired code");
    }
}
