package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class SubscriptionNotFoundException extends ApiException {
    public SubscriptionNotFoundException() {
        super(HttpStatus.NOT_FOUND, "SUBSCRIPTION_NOT_FOUND", "No active subscription found");
    }
}
