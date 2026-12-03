package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The customer has not consented (OTP or signed form) to their profile being published, so the account cannot be activated yet. */
public class CustomerConsentRequiredException extends ApiException {
    public CustomerConsentRequiredException() {
        super(HttpStatus.CONFLICT, "CUSTOMER_CONSENT_REQUIRED",
                "The customer's consent to publish the profile has not been recorded yet");
    }
}
