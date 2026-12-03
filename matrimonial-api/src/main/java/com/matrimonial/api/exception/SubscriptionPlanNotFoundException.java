package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class SubscriptionPlanNotFoundException extends ApiException {
    public SubscriptionPlanNotFoundException() {
        super(HttpStatus.NOT_FOUND, "SUBSCRIPTION_PLAN_NOT_FOUND", "Subscription plan not found");
    }
}
