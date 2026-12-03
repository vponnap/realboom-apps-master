package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class DuplicateSubscriptionPlanException extends ApiException {
    public DuplicateSubscriptionPlanException() {
        super(HttpStatus.CONFLICT, "DUPLICATE_SUBSCRIPTION_PLAN", "An active plan with this name already exists");
    }
}
