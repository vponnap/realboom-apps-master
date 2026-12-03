package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** A shared plan belongs to the platform organization: other organizations see it but make their own copy to change it. */
public class SubscriptionPlanReadOnlyException extends ApiException {
    public SubscriptionPlanReadOnlyException() {
        super(HttpStatus.FORBIDDEN, "SUBSCRIPTION_PLAN_READ_ONLY",
                "This plan is shared by every organization. Duplicate it to make a plan of your own.");
    }
}
