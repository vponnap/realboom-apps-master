package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The number is not a valid phone number, so no code can be sent to it. */
public class InvalidPhoneNumberException extends ApiException {
    public InvalidPhoneNumberException() {
        super(HttpStatus.BAD_REQUEST, "INVALID_PHONE_NUMBER", "Enter a valid mobile number, with the country code if it is not Indian");
    }
}
