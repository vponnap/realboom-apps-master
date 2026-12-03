package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** This deployment needs a plan chosen when a fee is collected, so the amount follows the plan. */
public class PlanRequiredException extends ApiException {
    public PlanRequiredException() {
        super(HttpStatus.BAD_REQUEST, "PLAN_REQUIRED", "Choose a plan so the amount to collect is known");
    }
}
